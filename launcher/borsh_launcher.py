"""Borsh Launcher — сам находит Minecraft, ставит 1.21.4 + Fabric + Borsh Visual и запускает игру.

Запуск из исходников:  pip install -r requirements.txt  &&  python borsh_launcher.py
"""
import base64, glob, hashlib, json, os, re, shutil, struct, subprocess, sys, threading, time, traceback
import urllib.error, urllib.request, urllib.parse, uuid
from pathlib import Path

import minecraft_launcher_lib as mll
from minecraft_launcher_lib import mod_loader, runtime

APP_VERSION = "1.7.2"
MC = "1.21.4"
LOADER = "0.16.10"
FABRIC_API = "0.119.2+1.21.4"
FABRIC_API_URL = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{FABRIC_API}/fabric-api-{FABRIC_API}.jar"
UA = f"BorshLauncher/{APP_VERSION}"
NICK_RE = re.compile(r"^[A-Za-z0-9_]{3,16}$")

BASE = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))      # внутри .exe — распакованные ресурсы
HERE = Path(__file__).resolve().parent
WEB = BASE / "web"
DATA = Path(os.getenv("APPDATA") or Path.home()) / "BorshLauncher"
CFG_FILE = DATA / "config.json"
SKIN_FILE = DATA / "skin.png"
LOG_FILE = DATA / "launcher.log"

STATUS_RU = [("librar", "Библиотеки"), ("asset", "Ресурсы игры"), ("java", "Java"), ("runtime", "Java"),
             ("jar", "Файлы игры"), ("fabric", "Fabric"), ("complete", "Готово")]


def log(*a):
    try:
        DATA.mkdir(parents=True, exist_ok=True)
        with open(LOG_FILE, "a", encoding="utf-8") as f:
            f.write(time.strftime("%H:%M:%S ") + " ".join(str(x) for x in a) + "\n")
    except OSError:
        pass


def offline_uuid(name: str) -> str:
    """Тот же UUID, что считает сам Minecraft для офлайн-игрока."""
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode("utf-8")).digest())
    h[6] = (h[6] & 0x0F) | 0x30
    h[8] = (h[8] & 0x3F) | 0x80
    # Launcher arguments use Minecraft's canonical UUID representation.
    return str(uuid.UUID(bytes=bytes(h)))


def total_ram_gb() -> int:
    try:
        import ctypes

        class MS(ctypes.Structure):
            _fields_ = [("l", ctypes.c_ulong), ("m", ctypes.c_ulong)] + [(n, ctypes.c_ulonglong) for n in
                       ("tp", "ap", "tpf", "apf", "tv", "av", "ae")]
        s = MS(); s.l = ctypes.sizeof(MS)
        ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(s))
        return int(s.tp // (1024 ** 3))
    except Exception:
        return 8


def data_url(png: bytes) -> str:
    return "data:image/png;base64," + base64.b64encode(png).decode()


def png_size(data: bytes):
    if data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", data[16:24])


def http_get(url: str, timeout=20) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def find_mod_jar():
    """Мод кладётся рядом: <exe>/mod/*.jar (CI) или ../build/libs/*.jar (локальная сборка)."""
    pats = [BASE / "mod" / "*.jar", HERE / "mod" / "*.jar", HERE.parent / "build" / "libs" / "*.jar"]
    found = []
    for p in pats:
        found += [Path(x) for x in glob.glob(str(p)) if "sources" not in x and "-dev" not in x]
    return max(found, key=lambda p: p.stat().st_mtime) if found else None


class Config(dict):
    DEFAULTS = {"nick": "", "pet": 0, "cosmetic": 0, "kill_effect": "", "ram": 0, "playtime": 0, "skin_model": "auto-detect",
                "premium_name": "", "premium_uuid": "", "profiles": []}

    def __init__(self):
        super().__init__(self.DEFAULTS)
        try:
            self.update(json.loads(CFG_FILE.read_text(encoding="utf-8")))
        except (OSError, ValueError):
            pass
        if not NICK_RE.match(str(self["nick"])):
            user = re.sub(r"[^A-Za-z0-9_]", "", os.getenv("USERNAME", ""))[:16]
            self["nick"] = user if len(user) >= 3 else "Player"
        try: self["pet"] = max(0, min(7, int(self.get("pet", 0))))
        except (TypeError, ValueError): self["pet"] = 0
        try: self["cosmetic"] = max(0, min(5, int(self.get("cosmetic", 0))))
        except (TypeError, ValueError): self["cosmetic"] = 0
        self["kill_effect"] = "SHAHED" if str(self.get("kill_effect", "")).upper() == "SHAHED" else ""
        if not self["ram"]:
            self["ram"] = 4 if total_ram_gb() >= 8 else 2
        profiles = self.get("profiles")
        if not isinstance(profiles, list):
            profiles = []
        clean = []
        for name in profiles:
            name = str(name)
            if NICK_RE.fullmatch(name) and name.casefold() not in [x.casefold() for x in clean]:
                clean.append(name)
        if str(self["nick"]).casefold() not in [x.casefold() for x in clean]:
            clean.insert(0, str(self["nick"]))
        self["profiles"] = clean
        self.save()

    def save(self):
        """Persist launcher state atomically so the selected nick is used by the next game launch."""
        tmp = CFG_FILE.with_suffix(CFG_FILE.suffix + ".tmp")
        try:
            DATA.mkdir(parents=True, exist_ok=True)
            tmp.write_text(json.dumps(self, ensure_ascii=False, indent=1), encoding="utf-8")
            os.replace(tmp, CFG_FILE)
            return True
        except OSError as e:
            try:
                tmp.unlink(missing_ok=True)
            except OSError:
                pass
            log("config save failed", e)
            return False


class Api:
    """Методы этого класса вызываются из интерфейса (window.pywebview.api.*)."""

    def __init__(self):
        self._window = None
        self.cfg = Config()
        self._busy = False
        self._lock = threading.Lock()

    # ── пути ──
    def _mc(self) -> Path:
        return Path(mll.utils.get_minecraft_directory())

    def _inst(self) -> Path:
        return self._mc() / "borsh"

    def _fabric_id(self) -> str:
        return f"fabric-loader-{LOADER}-{MC}"

    def _friends_file(self) -> Path:
        # gameDirectory у Fabric равен .minecraft/borsh, поэтому это тот же config,
        # который использует Friends.java внутри игры.
        return self._inst() / "config" / "borshfriends.txt"

    def friends(self):
        path = self._friends_file()
        try:
            if not path.exists():
                return {"ok": True, "friends": []}
            result, seen = [], set()
            for line in path.read_text(encoding="utf-8").splitlines():
                nick = line.strip()
                key = nick.lower()
                if NICK_RE.fullmatch(nick) and key not in seen:
                    result.append(nick)
                    seen.add(key)
            result.sort(key=str.casefold)
            return {"ok": True, "friends": result}
        except (OSError, UnicodeError) as e:
            log("friends read failed", e)
            return {"ok": False, "error": "Не удалось прочитать список друзей"}

    def add_friend(self, nick):
        nick = str(nick).strip()
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Ник: 3–16 символов, латиница, цифры и _"}
        if nick.casefold() == str(self.cfg["nick"]).casefold():
            return {"ok": False, "error": "Нельзя добавить самого себя"}
        current = self.friends()
        if not current["ok"]:
            return current
        if any(n.casefold() == nick.casefold() for n in current["friends"]):
            return {"ok": False, "error": "Этот игрок уже в друзьях"}
        return self._write_friends(current["friends"] + [nick])

    def remove_friend(self, nick):
        nick = str(nick).strip()
        current = self.friends()
        if not current["ok"]:
            return current
        updated = [n for n in current["friends"] if n.casefold() != nick.casefold()]
        if len(updated) == len(current["friends"]):
            return {"ok": False, "error": "Игрок не найден в списке"}
        return self._write_friends(updated)

    def _write_friends(self, names):
        path = self._friends_file()
        try:
            path.parent.mkdir(parents=True, exist_ok=True)
            tmp = path.with_suffix(path.suffix + ".tmp")
            tmp.write_text("".join(n + "\n" for n in names), encoding="utf-8")
            os.replace(tmp, path)
            return {"ok": True, "friends": names}
        except OSError as e:
            log("friends write failed", e)
            return {"ok": False, "error": "Не удалось сохранить список друзей"}

    # ── состояние ──
    def _skin_bytes(self) -> bytes:
        if SKIN_FILE.exists():
            return SKIN_FILE.read_bytes()
        return (WEB / "default_skin.png").read_bytes()

    def status(self):
        mc, inst, jar = self._mc(), self._inst(), find_mod_jar()
        mod = inst / "mods" / "borshvisual.jar"
        return {"installed": {
                    "mc": (mc / "versions" / MC / f"{MC}.json").exists() and (mc / "versions" / MC / f"{MC}.jar").exists(),
                    "fabric": (mc / "versions" / self._fabric_id() / f"{self._fabric_id()}.json").exists(),
                    "fabricapi": (inst / "mods" / f"fabric-api-{FABRIC_API}.jar").exists(),
                    "mod": mod.exists() and (jar is None or mod.stat().st_size == jar.stat().st_size)},
                "mod_found": jar is not None}

    def init(self):
        c, mc, jar = self.cfg, self._mc(), find_mod_jar()
        m = re.search(r"(\d+\.\d+\.\d+)", jar.name) if jar else None
        st = self.status()
        return {"version": APP_VERSION, "nick": c["nick"], "pet": c["pet"], "cosmetic": c.get("cosmetic", 0), "kill_effect": c.get("kill_effect", ""), "ram": c["ram"], "playtime": c["playtime"],
                "skin": data_url(self._skin_bytes()), "model": c["skin_model"],
                "mc_dir": str(mc), "inst_dir": str(self._inst()), "mc_found": mc.exists(),
                "mc_version": MC, "fabric_version": LOADER, "fabric_api": FABRIC_API,
                "mod_version": m.group(1) if m else APP_VERSION, **st}

    # ── настройки ──
    def set_nick(self, nick):
        nick = str(nick).strip()
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Ник: 3–16 символов, латиница, цифры и _"}
        if self.cfg["premium_name"] and nick.casefold() != self.cfg["premium_name"].casefold():
            # Custom/offline nickname is a different identity; don't reuse an old premium UUID.
            self.cfg["premium_uuid"] = self.cfg["premium_name"] = ""
        self.cfg["nick"] = nick
        profiles = list(self.cfg.get("profiles", []))
        existing = next((n for n in profiles if str(n).casefold() == nick.casefold()), None)
        if existing is None:
            profiles.append(nick)
        elif existing != nick:
            profiles[profiles.index(existing)] = nick
        self.cfg["profiles"] = profiles
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить ник в конфигурацию лаунчера"}
        log("active offline profile saved", nick)
        return {"ok": True, "nick": nick, "restart_required": True}

    def profiles(self):
        return {"ok": True, "profiles": [{"nick": n, "active": n.casefold() == self.cfg["nick"].casefold(),
                                          "type": "Offline"} for n in self.cfg["profiles"]]}

    def add_profile(self, nick):
        nick = str(nick).strip()
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Ник: 3–16 символов, латиница, цифры и _"}
        if any(n.casefold() == nick.casefold() for n in self.cfg["profiles"]):
            return {"ok": False, "error": "Аккаунт с таким ником уже есть"}
        self.cfg["profiles"].append(nick)
        self.cfg.save()
        return self.profiles()

    def select_profile(self, nick):
        nick = str(nick).strip()
        found = next((n for n in self.cfg["profiles"] if str(n).casefold() == nick.casefold()), None)
        if not found:
            return {"ok": False, "error": "Профиль не найден"}
        self.cfg["nick"] = found
        self.cfg["premium_name"] = self.cfg["premium_uuid"] = ""
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить выбранный профиль"}
        log("active offline profile selected", found)
        return {"ok": True, "nick": found, "restart_required": True, **self.profiles()}

    def remove_profile(self, nick):
        nick = str(nick).strip()
        if nick.casefold() == self.cfg["nick"].casefold():
            return {"ok": False, "error": "Нельзя удалить активный профиль"}
        before = len(self.cfg["profiles"])
        self.cfg["profiles"] = [n for n in self.cfg["profiles"] if n.casefold() != nick.casefold()]
        if len(self.cfg["profiles"]) == before:
            return {"ok": False, "error": "Профиль не найден"}
        self.cfg.save()
        return self.profiles()

    def set_pet(self, i):
        self.cfg["pet"] = max(0, min(7, int(i))); self.cfg.save(); return True

    def set_cosmetic(self, i):
        self.cfg["cosmetic"] = max(0, min(5, int(i))); self.cfg.save(); return True

    def set_kill_effect(self, effect):
        self.cfg["kill_effect"] = "SHAHED" if str(effect).upper() == "SHAHED" else ""
        self.cfg.save()
        inst = self._inst()
        try:
            cfg = inst / "config"; cfg.mkdir(parents=True, exist_ok=True)
            (cfg / "borshkillfx.txt").write_text(self.cfg["kill_effect"], encoding="utf-8")
        except OSError as e:
            log("kill effect config write failed", e)
            return {"ok": False, "error": str(e)}
        return {"ok": True}

    def preview_kill_effect(self):
        inst = self._inst()
        try:
            cfg = inst / "config"; cfg.mkdir(parents=True, exist_ok=True)
            (cfg / "borshkilldemo.txt").write_text("1", encoding="utf-8")
            return {"ok": True}
        except OSError as e:
            return {"ok": False, "error": str(e)}

    def set_ram(self, gb):
        self.cfg["ram"] = max(2, min(16, int(gb))); self.cfg.save(); return True

    # ── скин ──
    def _store_skin(self, data: bytes, model="auto-detect"):
        DATA.mkdir(parents=True, exist_ok=True)
        SKIN_FILE.write_bytes(data)
        self.cfg["skin_model"] = model; self.cfg.save()
        return {"ok": True, "skin": data_url(data), "model": model}

    def pick_skin(self):
        import webview
        kind = webview.FileDialog.OPEN if hasattr(webview, "FileDialog") else webview.OPEN_DIALOG
        res = self._window.create_file_dialog(kind, allow_multiple=False, file_types=("PNG (*.png)",))
        if not res:
            return {"ok": False, "cancelled": True}
        try:
            data = Path(res[0]).read_bytes()
        except OSError as e:
            return {"ok": False, "error": str(e)}
        if png_size(data) not in ((64, 64), (64, 32)):
            return {"ok": False, "error": "Нужен PNG-скин 64×64 (или 64×32)"}
        if len(data) > 1_000_000:
            return {"ok": False, "error": "Файл слишком большой"}
        self.cfg["premium_name"] = self.cfg["premium_uuid"] = ""
        return self._store_skin(data)

    def fetch_skin(self, name):
        name = str(name).strip()
        if not NICK_RE.match(name):
            return {"ok": False, "error": "Некорректный ник"}
        try:
            try:
                prof = json.loads(http_get("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name))
            except urllib.error.HTTPError as e:
                if e.code not in (404, 403):
                    raise
                prof = json.loads(http_get("https://api.mojang.com/users/profiles/minecraft/" + name))
            sess = json.loads(http_get("https://sessionserver.mojang.com/session/minecraft/profile/" + prof["id"]))
            tex = next(p for p in sess["properties"] if p["name"] == "textures")
            skin = json.loads(base64.b64decode(tex["value"]))["textures"].get("SKIN")
            if not skin:
                return {"ok": False, "error": "У этого игрока нет своего скина"}
            data = http_get(skin["url"].replace("http://", "https://"))
        except urllib.error.HTTPError as e:
            return {"ok": False, "error": "Игрок не найден" if e.code in (204, 404) else "Mojang просит подождать, попробуй через минуту" if e.code == 429 else f"Ошибка Mojang ({e.code})"}
        except (urllib.error.URLError, OSError, TimeoutError):
            return {"ok": False, "error": "Нет соединения с интернетом"}
        except (ValueError, KeyError, StopIteration, json.JSONDecodeError):
            return {"ok": False, "error": "Не удалось разобрать ответ Mojang"}
        if png_size(data) not in ((64, 64), (64, 32)):
            return {"ok": False, "error": "Скин в неожиданном формате"}
        model = "slim" if skin.get("metadata", {}).get("model") == "slim" else "default"
        self.cfg["nick"], self.cfg["premium_name"], self.cfg["premium_uuid"] = prof["name"], prof["name"], prof["id"]
        r = self._store_skin(data, model)
        r["nick"] = prof["name"]
        return r

    def reset_skin(self):
        try:
            SKIN_FILE.unlink()
        except OSError:
            pass
        self.cfg["skin_model"] = "auto-detect"; self.cfg.save()
        return {"ok": True, "skin": data_url(self._skin_bytes()), "model": "auto-detect"}


    def install_modrinth(self, project_id, game_version="1.21.4"):
        """Install the latest Fabric Modrinth release compatible with the selected MC version."""
        project_id = str(project_id).strip()
        game_version = str(game_version).strip()
        if not re.fullmatch(r"[A-Za-z0-9]{8}", project_id):
            return {"ok": False, "error": "Некорректный ID проекта Modrinth"}
        if game_version not in ("1.21.4", "1.21.1", "1.20.6"):
            return {"ok": False, "error": "Эта версия Minecraft пока не поддерживается"}
        try:
            url = ("https://api.modrinth.com/v2/project/" + project_id +
                   "/version?game_versions=" + urllib.parse.quote(json.dumps([game_version])) +
                   "&loaders=" + urllib.parse.quote(json.dumps(["fabric"])))
            versions = json.loads(http_get(url, timeout=25))
            if not versions:
                return {"ok": False, "error": "Нет релиза для Fabric и Minecraft " + game_version}
            version = versions[0]
            required = [d for d in version.get("dependencies", []) if d.get("dependency_type") == "required"]
            if required:
                return {"ok": False, "error": "У мода есть обязательные зависимости. Сначала установи их отдельно: " +
                        ", ".join(str(d.get("project_id") or d.get("version_id") or "dependency") for d in required[:4])}
            file = next((f for f in version.get("files", []) if f.get("primary")), None)
            if not file:
                file = next(iter(version.get("files", [])), None)
            if not file or not str(file.get("filename", "")).lower().endswith(".jar"):
                return {"ok": False, "error": "У релиза не найден JAR-файл"}
            data = http_get(file["url"], timeout=60)
            if len(data) > 100 * 1024 * 1024:
                return {"ok": False, "error": "Файл слишком большой (лимит 100 МБ)"}
            expected = (file.get("hashes") or {}).get("sha512")
            if expected and hashlib.sha512(data).hexdigest().lower() != expected.lower():
                return {"ok": False, "error": "Контрольная сумма файла не совпала"}
            target_dir = self._inst() / "mods"
            target_dir.mkdir(parents=True, exist_ok=True)
            filename = re.sub(r"[^A-Za-z0-9._ -]", "_", file["filename"])
            target = target_dir / filename
            if target.exists():
                return {"ok": True, "name": file["filename"], "already_installed": True}
            tmp = target.with_suffix(target.suffix + ".part")
            tmp.write_bytes(data)
            os.replace(tmp, target)
            log("Modrinth installed", project_id, filename, game_version)
            return {"ok": True, "name": file["filename"]}
        except urllib.error.HTTPError as e:
            return {"ok": False, "error": f"Modrinth вернул HTTP {e.code}"}
        except (urllib.error.URLError, OSError, TimeoutError) as e:
            return {"ok": False, "error": "Не удалось скачать мод: " + str(e)}
        except (ValueError, KeyError, TypeError) as e:
            return {"ok": False, "error": "Не удалось обработать релиз Modrinth: " + str(e)}

    # ── окно ──
    def minimize(self):
        self._window.minimize()

    def close(self):
        self._window.destroy()

    def open_folder(self):
        p = self._inst() if self._inst().exists() else self._mc()
        p.mkdir(parents=True, exist_ok=True)
        if hasattr(os, "startfile"):
            os.startfile(str(p))
        else:
            subprocess.Popen(["xdg-open", str(p)])
        return True

    # ── запуск игры ──
    def _emit(self, **evt):
        try:
            self._window.evaluate_js("window.onLaunchEvent && window.onLaunchEvent(%s)" % json.dumps(evt))
        except Exception as e:                                   # окно могли закрыть
            log("emit failed", e)

    def launch(self):
        with self._lock:
            if self._busy:
                return {"ok": False, "error": "Уже запускается"}
            if find_mod_jar() is None:
                return {"ok": False, "error": "Не нашёл borshvisual.jar рядом с лаунчером (папка mod/). Скачай лаунчер из свежей сборки GitHub Actions."}
            self._busy = True
        threading.Thread(target=self._run, daemon=True).start()
        return {"ok": True}

    def _progress(self, lo, hi, text_ref):
        st = {"max": 1}

        def prog(v):
            self._emit(state="progress", text=text_ref[0], pct=lo + (hi - lo) * min(1.0, v / max(1, st["max"])))

        def status(t):
            tl = str(t).lower()
            text_ref[0] = next((ru for k, ru in STATUS_RU if k in tl), text_ref[0])

        def mx(v):
            st["max"] = v
        return {"setStatus": status, "setProgress": prog, "setMax": mx}

    def _run(self):
        try:
            mc, inst, jar = self._mc(), self._inst(), find_mod_jar()
            mc.mkdir(parents=True, exist_ok=True); inst.mkdir(parents=True, exist_ok=True)
            (inst / "mods").mkdir(exist_ok=True); (inst / "config").mkdir(exist_ok=True); (inst / "logs").mkdir(exist_ok=True)
            text = ["Minecraft"]
            self._emit(state="progress", text="Ищу Minecraft", pct=2)

            # 1) ванильная 1.21.4 + Java от Mojang (если уже скачано — быстро пропустит)
            mll.install.install_minecraft_version(MC, str(mc), callback=self._progress(3, 58, text))

            # 2) Java
            info = runtime.get_version_runtime_information(MC, str(mc))
            java = runtime.get_executable_path(info["name"], str(mc)) if info else None
            java = java or mll.utils.get_java_executable()
            if java.lower().endswith("java.exe") and os.path.exists(java[:-8] + "javaw.exe"):
                java = java[:-8] + "javaw.exe"                    # без чёрного окна консоли

            # 3) Fabric
            vid = self._fabric_id()
            if not (mc / "versions" / vid / f"{vid}.json").exists():
                text[0] = "Fabric"; self._emit(state="progress", text="Fabric", pct=60)
                vid = mod_loader.get_mod_loader("fabric").install(MC, str(mc), loader_version=LOADER,
                                                                 callback=self._progress(60, 78, text), java=java)

            # 4) моды: Fabric API + Borsh Visual
            text[0] = "Моды"; self._emit(state="progress", text="Моды", pct=80)
            for old in (inst / "mods").glob("fabric-api-*.jar"):
                if old.name != f"fabric-api-{FABRIC_API}.jar":
                    old.unlink(missing_ok=True)
            api_jar = inst / "mods" / f"fabric-api-{FABRIC_API}.jar"
            if not api_jar.exists():
                tmp = api_jar.with_suffix(".part")
                tmp.write_bytes(http_get(FABRIC_API_URL, timeout=60))
                tmp.replace(api_jar)
            self._emit(state="progress", text="Моды", pct=92)
            dst = inst / "mods" / "borshvisual.jar"
            if not dst.exists() or dst.stat().st_size != jar.stat().st_size or dst.read_bytes() != jar.read_bytes():
                shutil.copyfile(jar, dst)

            # 5) настройки для мода (питомец и косметика) и русский язык по умолчанию
            (inst / "config" / "borshpet.txt").write_text(str(self.cfg["pet"]), encoding="utf-8")
            (inst / "config" / "borshcosmetic.txt").write_text(str(max(0, min(5, int(self.cfg.get("cosmetic", 0))))), encoding="utf-8")
            (inst / "config" / "borshkillfx.txt").write_text(str(self.cfg.get("kill_effect", "")), encoding="utf-8")
            if not (inst / "options.txt").exists():
                (inst / "options.txt").write_text("lang:ru_ru\n", encoding="utf-8")

            # 6) команда запуска
            # Read the active profile immediately before command creation. The Minecraft
            # session name is fixed at startup; changing it in the launcher applies next run.
            nick = str(self.cfg.get("nick", "")).strip()
            if not NICK_RE.fullmatch(nick):
                raise ValueError("Сначала задай игровой ник (3–16 символов: A–Z, 0–9, _).")
            premium_name = str(self.cfg.get("premium_name", ""))
            premium_uuid = str(self.cfg.get("premium_uuid", ""))
            pu = premium_uuid if premium_name.casefold() == nick.casefold() and premium_uuid else ""
            player_uuid = pu or offline_uuid(nick)
            options = {"username": nick, "uuid": player_uuid, "token": "0",
                       "executablePath": java, "gameDirectory": str(inst),
                       "jvmArguments": [f"-Xmx{self.cfg['ram']}G", "-Xms1G"],
                       "launcherName": "BorshLauncher", "launcherVersion": APP_VERSION}
            cmd = mll.command.get_minecraft_command(vid, str(mc), options)
            # Ensure the resolved game arguments carry exactly the profile shown in the UI.
            def force_arg(flag, value):
                if flag in cmd:
                    index = cmd.index(flag)
                    if index + 1 < len(cmd):
                        cmd[index + 1] = str(value)
                    else:
                        cmd.append(str(value))
                else:
                    cmd.extend([flag, str(value)])
            force_arg("--username", nick)
            force_arg("--uuid", player_uuid)
            log("launching Minecraft profile", nick, "uuid", player_uuid, "mode", "premium" if pu else "offline")
            self._emit(state="progress", text=f"Запускаю: {nick}", pct=98)

            logf = open(inst / "logs" / "borsh-launcher.log", "wb")
            t0 = time.time()
            proc = subprocess.Popen(cmd, cwd=str(inst), stdout=logf, stderr=subprocess.STDOUT,
                                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
            self._emit(state="running")
            threading.Thread(target=self._watch, args=(proc, t0, logf, inst), daemon=True).start()
        except Exception as e:
            log("launch failed", traceback.format_exc())
            self._busy = False
            self._emit(state="error", text=self._human(e))

    def _watch(self, proc, t0, logf, inst):
        code = proc.wait()
        logf.close()
        dur = int(time.time() - t0)
        self.cfg["playtime"] += dur; self.cfg.save()
        self._busy = False
        if code != 0 and dur < 40:
            try:
                tail = (inst / "logs" / "borsh-launcher.log").read_text(errors="replace")[-350:].strip()
            except OSError:
                tail = ""
            self._emit(state="error", text=f"Игра закрылась с ошибкой (код {code}).\n{tail}\nЛог: {inst / 'logs' / 'borsh-launcher.log'}")
        else:
            self._emit(state="closed", playtime=self.cfg["playtime"])

    @staticmethod
    def _human(e: Exception) -> str:
        if isinstance(e, (urllib.error.URLError, TimeoutError, ConnectionError)) or "Connection" in type(e).__name__:
            return "Нет соединения с интернетом — для первой установки нужна сеть."
        return f"{type(e).__name__}: {e}"


def main():
    import webview
    DATA.mkdir(parents=True, exist_ok=True)
    api = Api()
    win = webview.create_window("Borsh Launcher", str(WEB / "index.html"), js_api=api, width=1180, height=700,
                                resizable=False, frameless=True, easy_drag=False, background_color="#0b0a14", text_select=False)
    api._window = win
    webview.start(debug="--debug" in sys.argv)


if __name__ == "__main__":
    main()
