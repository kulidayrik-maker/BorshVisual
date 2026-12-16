"""Borsh Launcher — сам находит Minecraft, ставит 1.21.4 + Fabric + Borsh Visual и запускает игру.

Запуск из исходников:  pip install -r requirements.txt  &&  python borsh_launcher.py
"""
import base64, glob, hashlib, json, os, re, shutil, struct, subprocess, sys, threading, time, traceback, webbrowser, http.server, secrets, zipfile
import urllib.error, urllib.request, urllib.parse, uuid
from pathlib import Path

import minecraft_launcher_lib as mll
from minecraft_launcher_lib import mod_loader, runtime

APP_VERSION = "3.1.22-v25.10"
MOD_BUILD_VERSION = "1.8.30-v25.10"  # Fabric mod build shipped with this launcher
MC = "1.21.4"
LOADER = "0.16.10"
FABRIC_API = "0.119.2+1.21.4"
FABRIC_API_URL = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{FABRIC_API}/fabric-api-{FABRIC_API}.jar"
UA = f"BorshLauncher/{APP_VERSION}"
NICK_RE = re.compile(r"^[A-Za-z0-9_]{3,16}$")

BASE = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))      # внутри .exe — распакованные ресурсы
HERE = Path(__file__).resolve().parent
try:
    _build_config = json.loads((BASE / "build_config.json").read_text(encoding="utf-8-sig"))
    if not isinstance(_build_config, dict): _build_config = {}
except (OSError, ValueError):
    _build_config = {}
DEFAULT_BORSH_API_URL = str(os.getenv("BORSH_API_URL") or _build_config.get("api_url") or "").strip().rstrip("/")
DEFAULT_ACCOUNT_SITE_URL = str(os.getenv("BORSH_ACCOUNT_WEB_URL") or _build_config.get("account_site_url") or "").strip().rstrip("/")
DEFAULT_DISCORD_APP_ID = str(os.getenv("BORSH_DISCORD_APP_ID") or _build_config.get("discord_app_id") or "").strip()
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


def mod_jar_metadata(path: Path):
    """Read the real Fabric mod id/version from the packaged JAR."""
    try:
        with zipfile.ZipFile(path, "r") as archive:
            data = json.loads(archive.read("fabric.mod.json").decode("utf-8"))
        if data.get("id") != "borshvisual":
            return None
        return {"id": data.get("id"), "version": str(data.get("version", "unknown"))}
    except (OSError, KeyError, ValueError, zipfile.BadZipFile, UnicodeDecodeError):
        return None



def jar_has_conflicting_wearable_renderer(path: Path) -> bool:
    """Detect old Borsh builds and standalone Pulse Cosmetics renderers.

    Both can draw the same imported wearable at once. We identify the renderer
    by class signatures, not just fabric.mod.json IDs, because old builds can
    use a renamed mod id.
    """
    markers = {
        # Borsh renderer from old/renamed BorshVisual builds.
        "ua/borsh/ModelCosmetics.class",
        "ua/borsh/WorldVisuals.class",
        # Pulse free build that owns the same Pulse cosmetic model pipeline.
        "ru/pulse/cosmetic/render/CosmeticFeatureRenderer.class",
        "ru/pulse/cosmetic/geckolib/GeckolibCosmeticRenderer.class",
        "ru/pulse/cosmetic/CosmeticTextureManager.class",
    }
    try:
        with zipfile.ZipFile(path, "r") as archive:
            names = set(archive.namelist())
        return bool(markers.intersection(names))
    except (OSError, zipfile.BadZipFile):
        return False

def quarantine_conflicting_wearable_renderers(mods_dir: Path, backup_dir: Path, keep: Path | None = None,
                                                release_tag: str = "v25.10") -> list[str]:
    """Move competing cosmetic renderers out of the active game mods directory.

    This is also called when the user changes a wearable while Minecraft is open.
    Moving a loaded JAR cannot unload its classes from the current JVM, so callers
    must tell the user to restart Minecraft when this returns any paths.
    """
    moved: list[str] = []
    if not mods_dir.exists():
        return moved
    # Fabric's active gameDirectory is the launcher instance; inspect all JARs
    # below its mods folder so nested mod collections cannot evade the check.
    for old_jar in sorted(mods_dir.rglob("*.jar")):
        if keep is not None and old_jar.resolve() == keep.resolve():
            continue
        same_mod_id = bool(mod_jar_metadata(old_jar))
        has_old_renderer = jar_has_conflicting_wearable_renderer(old_jar)
        if not (same_mod_id or has_old_renderer):
            continue
        backup_dir.mkdir(parents=True, exist_ok=True)
        relative = old_jar.relative_to(mods_dir)
        safe_name = "__".join(relative.parts)
        backup = backup_dir / (safe_name + f".{release_tag}")
        suffix = 1
        while backup.exists():
            backup = backup_dir / (safe_name + f".{release_tag}-{suffix}")
            suffix += 1
        shutil.move(str(old_jar), str(backup))
        moved.append(str(relative))
        log("quarantined duplicate wearable renderer", str(relative), "->", backup.name,
            "same_mod_id=" + str(same_mod_id), "conflicting_renderer_signature=" + str(has_old_renderer))
    return moved


def write_wearable_selection(target: Path, payload: dict) -> None:
    """Atomically replace the single active wearable document, never append selections."""
    target.parent.mkdir(parents=True, exist_ok=True)
    # Unique temporary name avoids two rapid UI requests sharing the same .tmp file.
    tmp = target.with_name(target.name + "." + uuid.uuid4().hex + ".tmp")
    try:
        tmp.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        os.replace(tmp, target)
    finally:
        try:
            tmp.unlink(missing_ok=True)
        except OSError:
            pass


def mod_file_hash(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def find_mod_jar():
    """Find only the Borsh Visual JAR embedded by this launcher's CI build."""
    pats = [BASE / "mod" / "*.jar", HERE / "mod" / "*.jar", HERE.parent / "build" / "libs" / "*.jar"]
    found = []
    for pattern in pats:
        for candidate in glob.glob(str(pattern)):
            path = Path(candidate)
            if "sources" not in path.name and "-dev" not in path.name and mod_jar_metadata(path):
                found.append(path)
    return max(found, key=lambda path: path.stat().st_mtime) if found else None


class Config(dict):
    DEFAULTS = {"nick": "", "pet": 0, "cosmetic": 0, "model_cosmetic": 0, "kill_effect": "", "ram": 0, "playtime": 0, "skin_model": "auto-detect",
                "premium_name": "", "premium_uuid": "", "profiles": [],
                "auth_mode": "offline", "microsoft_name": "", "microsoft_uuid": "",
                "microsoft_refresh_token_enc": "", "microsoft_client_id": os.getenv("BORSH_MS_CLIENT_ID", ""),
                "account_profiles": {}, "account_active_nicks": {}, "last_borsh_account": "", "borsh_api_url": DEFAULT_BORSH_API_URL, "borsh_account_site_url": DEFAULT_ACCOUNT_SITE_URL, "borsh_access_token_enc": "", "discord_app_id": DEFAULT_DISCORD_APP_ID}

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
        try: self["model_cosmetic"] = max(0, min(9999, int(self.get("model_cosmetic", 0))))
        except (TypeError, ValueError): self["model_cosmetic"] = 0
        # Migrate legacy profiles that accidentally persisted more than one wearable.
        # Imported 3D model has priority; otherwise keep one legacy slot (effect before pet).
        if self["model_cosmetic"] > 0:
            self["pet"] = 0
            self["cosmetic"] = 0
        elif self["cosmetic"] > 0:
            self["pet"] = 0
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
        if self.get("auth_mode") not in ("offline", "microsoft"):
            self["auth_mode"] = "offline"
        if not str(self.get("borsh_api_url", "")).strip() and DEFAULT_BORSH_API_URL:
            self["borsh_api_url"] = DEFAULT_BORSH_API_URL
        if not str(self.get("borsh_account_site_url", "")).strip() and DEFAULT_ACCOUNT_SITE_URL:
            self["borsh_account_site_url"] = DEFAULT_ACCOUNT_SITE_URL
        self["microsoft_client_id"] = str(self.get("microsoft_client_id") or os.getenv("BORSH_MS_CLIENT_ID", "")).strip()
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
        self._media_monitor = None
        self._account = str(self.cfg.get("last_borsh_account", "") or "") if self.cfg.get("borsh_access_token_enc") else None
        try:
            from discord_presence import LauncherPresence
            self._discord_presence = LauncherPresence(str(self.cfg.get("discord_app_id", "")))
            self._discord_presence.start()
        except Exception as e:
            self._discord_presence = None
            log("Discord presence init failed", type(e).__name__, str(e)[:160])

    # ── Borsh online account service ──
    def _api_base(self):
        return str(self.cfg.get("borsh_api_url", "") or os.getenv("BORSH_API_URL", "")).strip().rstrip("/")

    def set_auth_server_url(self, url):
        value = str(url or "").strip().rstrip("/")
        try:
            u = urllib.parse.urlparse(value)
            local = u.hostname in ("localhost", "127.0.0.1")
            if not u.hostname or (u.scheme != "https" and not (u.scheme == "http" and local)) or u.username or u.password or u.query or u.fragment:
                return {"ok": False, "error": "Укажи HTTPS-адрес сервера Borsh API (HTTP допустим только для localhost)."}
        except Exception:
            return {"ok": False, "error": "Некорректный адрес сервера."}
        old = self._api_base()
        self.cfg["borsh_api_url"] = value
        if old and old != value:
            self.cfg["borsh_access_token_enc"] = ""; self.cfg["last_borsh_account"] = ""; self._account = None
        return {"ok": bool(self.cfg.save()), "url": value}

    def auth_server_url(self):
        return {"url": self._api_base()}

    def set_account_website_url(self, url):
        value = str(url or "").strip().rstrip("/")
        if value:
            try:
                parsed = urllib.parse.urlparse(value)
                if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment:
                    return {"ok": False, "error": "Сайт аккаунтов должен иметь корректный HTTPS-адрес."}
            except Exception:
                return {"ok": False, "error": "Некорректный адрес сайта аккаунтов."}
        self.cfg["borsh_account_site_url"] = value
        return {"ok": bool(self.cfg.save()), "url": value}

    def account_website_url(self):
        return {"url": str(self.cfg.get("borsh_account_site_url", "") or os.getenv("BORSH_ACCOUNT_WEB_URL", "")).strip()}

    def open_account_website(self):
        value = str(self.cfg.get("borsh_account_site_url", "") or os.getenv("BORSH_ACCOUNT_WEB_URL", "")).strip()
        if not value:
            return {"ok": False, "error": "Сайт аккаунтов ещё не подключён. Его адрес появится после публикации сайта BorshVisual."}
        try:
            parsed = urllib.parse.urlparse(value)
            if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.password:
                return {"ok": False, "error": "В настройках указан некорректный HTTPS-адрес сайта."}
            webbrowser.open(value)
            return {"ok": True}
        except Exception:
            return {"ok": False, "error": "Не удалось открыть сайт аккаунтов."}

    def _auth_request(self, path, payload=None, method=None, auth=True):
        base = self._api_base()
        if not base: return {"ok": False, "error": "Сервер аккаунтов не настроен. Введи URL из инструкции Borsh."}
        headers = {"Content-Type": "application/json", "User-Agent": UA}
        if auth:
            token = self._read_borsh_token()
            if not token: return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
            headers["Authorization"] = "Bearer " + token
        data = None if payload is None else json.dumps(payload, ensure_ascii=False).encode("utf-8")
        req = urllib.request.Request(base + path, data=data, headers=headers, method=method or ("POST" if data is not None else "GET"))
        try:
            with urllib.request.urlopen(req, timeout=15) as response:
                result = json.loads(response.read().decode("utf-8"))
                return result if isinstance(result, dict) else {"ok": False, "error": "Некорректный ответ API"}
        except urllib.error.HTTPError as e:
            try: result = json.loads(e.read().decode("utf-8"))
            except Exception: result = {}
            return {"ok": False, "error": result.get("error") or f"Сервер аккаунтов: HTTP {e.code}"}
        except (urllib.error.URLError, TimeoutError, OSError, ValueError) as e:
            log("Borsh API request failed", path, type(e).__name__)
            return {"ok": False, "error": "Не удалось связаться с сервером аккаунтов. Проверь интернет и URL."}

    def _store_borsh_token(self, token):
        raw = str(token).encode("utf-8")
        if os.name == "nt":
            protected = self._dpapi_transform(raw, decrypt=False, entropy_label=b"BorshLauncher-Account-Access-v1")
        else:
            # Dev-only fallback; official Windows builds use DPAPI. Restrict config permissions.
            protected = b"DEV:" + base64.b64encode(raw)
        self.cfg["borsh_access_token_enc"] = base64.b64encode(protected).decode("ascii")

    def _read_borsh_token(self):
        value = str(self.cfg.get("borsh_access_token_enc", ""))
        if not value: return ""
        try:
            raw = base64.b64decode(value, validate=True)
            if raw.startswith(b"DEV:"): return base64.b64decode(raw[4:]).decode("utf-8")
            if os.name != "nt": return ""
            return self._dpapi_transform(raw, decrypt=True, entropy_label=b"BorshLauncher-Account-Access-v1").decode("utf-8")
        except Exception as e:
            log("Borsh token decrypt failed", type(e).__name__); return ""

    def _accept_auth_result(self, result):
        if not result.get("ok"): return result
        user = result.get("user") or {}
        username = str(user.get("username", ""))
        token = str(result.get("access_token", ""))
        if not username or len(token) < 30: return {"ok": False, "error": "Сервер вернул неполные данные аккаунта."}
        self._account = username
        self._store_borsh_token(token)
        self.cfg["last_borsh_account"] = username
        mapping = self.cfg.get("account_profiles") if isinstance(self.cfg.get("account_profiles"), dict) else {}
        profiles = mapping.get(username) if isinstance(mapping.get(username), list) else []
        if not profiles: profiles = [str(user.get("game_nick") or username)]
        clean=[]; seen=set()
        for item in profiles:
            n=str(item).strip()
            if NICK_RE.fullmatch(n) and n.casefold() not in seen: clean.append(n); seen.add(n.casefold())
        if not clean: clean=[username]
        mapping[username]=clean; self.cfg["account_profiles"]=mapping
        active_map=self.cfg.get("account_active_nicks") if isinstance(self.cfg.get("account_active_nicks"),dict) else {}
        active=str(active_map.get(username, user.get("game_nick") or clean[0]))
        if active.casefold() not in {x.casefold() for x in clean}: active=clean[0]
        active_map[username]=active; self.cfg["account_active_nicks"]=active_map
        self.cfg["profiles"]=clean; self.cfg["nick"]=active
        self.cfg.save()
        result.update({"username":username,"nick":active,"friend_code":user.get("friend_code","")})
        return result

    def account_status(self):
        if not self._read_borsh_token():
            return {"required": True, "authenticated": False, "username": "", "server_configured": bool(self._api_base()), "server_url": self._api_base()}
        result = self._auth_request("/v1/me")
        if not result.get("ok"):
            self._account = None
            return {"required": True, "authenticated": False, "username": "", "server_configured": bool(self._api_base()), "server_url": self._api_base(), "error": result.get("error", "Сессия истекла")}
        user = result.get("user", {})
        self._account = str(user.get("username", ""))
        return {"required": True, "authenticated": bool(self._account), "username": self._account, "server_configured": True, "server_url": self._api_base(), "friend_code": user.get("friend_code", "")}

    def create_game_token(self):
        """Mint a 12-hour token restricted to in-game presence and friend operations."""
        return self._auth_request("/v1/game-token", {})

    def change_account_password(self, current_password, new_password):
        new_password=str(new_password or "")
        if len(new_password)<10 or len(new_password)>128: return {"ok":False,"error":"Новый пароль должен содержать 10–128 символов."}
        result=self._auth_request("/v1/password",{"current_password":str(current_password or ""),"new_password":new_password})
        if result.get("ok") and result.get("access_token"):
            self._store_borsh_token(result["access_token"]); self.cfg.save()
        return result

    def login_account(self, username, password):
        username=str(username or "").strip(); password=str(password or "")
        result=self._auth_request("/v1/login",{"username":username,"password":password},auth=False)
        if not result.get("ok"):
            log("Borsh account login rejected", username, result.get("error", ""))
            return result
        accepted=self._accept_auth_result(result)
        log("Borsh account login accepted", username)
        return accepted

    def logout_account(self):
        old=self._account or ""
        try: self._auth_request("/v1/logout",{})
        except Exception: pass
        self._account=None
        self.cfg["borsh_access_token_enc"]=""; self.cfg["last_borsh_account"]=""
        self.cfg.save()
        log("Borsh account logged out", old)
        return {"ok":True}

    def _active_account_profiles(self):
        if not self._account:
            return list(self.cfg.get("profiles", []))
        mapping = self.cfg.get("account_profiles")
        if not isinstance(mapping, dict):
            mapping = {}
        profiles = mapping.get(self._account)
        if not isinstance(profiles, list) or not profiles:
            profiles = [self._account]
        clean, seen = [], set()
        for name in profiles:
            name = str(name).strip()
            if NICK_RE.fullmatch(name) and name.casefold() not in seen:
                clean.append(name); seen.add(name.casefold())
        if not clean:
            clean = [self._account]
        mapping[self._account] = clean
        self.cfg["account_profiles"] = mapping
        self.cfg["profiles"] = clean
        return clean

    def _save_active_account_profiles(self, profiles):
        clean, seen = [], set()
        for name in profiles:
            name = str(name).strip()
            if NICK_RE.fullmatch(name) and name.casefold() not in seen:
                clean.append(name); seen.add(name.casefold())
        if bool(self._account):
            mapping = self.cfg.get("account_profiles")
            if not isinstance(mapping, dict): mapping = {}
            mapping[self._account] = clean
            self.cfg["account_profiles"] = mapping
        self.cfg["profiles"] = clean

    def friend_code(self):
        if not self._account: return {"ok":False,"error":"Сначала войди в аккаунт Borsh."}
        result=self._auth_request("/v1/me")
        if not result.get("ok"): return result
        user=result.get("user",{})
        return {"ok":True,"code":user.get("friend_code",""),"username":user.get("username",self._account),"nick":user.get("game_nick",self._current_name())}

    # ── music / synced lyrics ──
    def search_music(self, provider, query):
        """Open an official provider search page; the launcher never scrapes protected pages."""
        providers = {
            "youtube": "https://www.youtube.com/results?search_query=",
            "spotify": "https://open.spotify.com/search/",
            "soundcloud": "https://soundcloud.com/search?q=",
        }
        provider = str(provider or "").lower().strip()
        query = str(query or "").strip()[:180]
        if provider not in providers:
            return {"ok": False, "error": "Неизвестный музыкальный сервис."}
        if not query:
            return {"ok": False, "error": "Введи название песни или видео."}
        try:
            webbrowser.open(providers[provider] + urllib.parse.quote(query, safe=""))
            return {"ok": True, "provider": provider}
        except Exception as exc:
            return {"ok": False, "error": str(exc)[:180]}

    def get_media_status(self):
        path = self._inst() / "config" / "borshvisual-media.json"
        result = {"title": "", "artist": "", "album": "", "source": "", "playing": False,
                  "position_seconds": 0, "duration_seconds": 0, "cover_data": ""}
        try:
            if path.exists():
                raw = json.loads(path.read_text(encoding="utf-8"))
                if isinstance(raw, dict):
                    for key in ("title", "artist", "album", "source", "playing", "position_seconds", "duration_seconds"):
                        if key in raw:
                            result[key] = raw[key]
            cover = path.with_name("borshvisual-media-cover.png")
            if cover.exists() and cover.stat().st_size <= 5 * 1024 * 1024:
                result["cover_data"] = base64.b64encode(cover.read_bytes()).decode("ascii")
        except (OSError, ValueError, TypeError) as exc:
            result["error"] = str(exc)[:160]
        return result

    def search_synced_lyrics(self, query):
        query = str(query or "").strip()[:180]
        if not query:
            return {"ok": False, "error": "Нет названия трека."}
        url = "https://lrclib.net/api/search?" + urllib.parse.urlencode({"q": query})
        req = urllib.request.Request(url, headers={"User-Agent": f"{UA} (BorshVisual synced lyrics)"})
        try:
            with urllib.request.urlopen(req, timeout=10) as response:
                data = json.loads(response.read(1_500_000).decode("utf-8"))
            if not isinstance(data, list):
                return {"ok": False, "error": "Сервис текстов вернул неожиданный ответ."}
            results = []
            for row in data[:12]:
                if not isinstance(row, dict):
                    continue
                synced = row.get("syncedLyrics")
                results.append({"id": row.get("id"), "track": str(row.get("trackName") or "")[:160],
                                "artist": str(row.get("artistName") or "")[:120],
                                "album": str(row.get("albumName") or "")[:120],
                                "duration": row.get("duration", 0), "has_synced": bool(synced),
                                "synced_lyrics": str(synced or "")[:100000]})
            return {"ok": True, "results": results}
        except urllib.error.HTTPError as exc:
            return {"ok": False, "error": f"LRCLIB HTTP {exc.code}"}
        except Exception as exc:
            return {"ok": False, "error": "Не удалось найти синхронный текст: " + str(exc)[:140]}

    def save_synced_lyrics(self, track, artist, lyrics):
        track, artist, lyrics = str(track or "")[:160], str(artist or "")[:120], str(lyrics or "")
        if not track or not lyrics or len(lyrics) > 100000:
            return {"ok": False, "error": "Пустой или слишком большой LRC-файл."}
        valid = []
        for line in lyrics.splitlines():
            line = line.strip()
            if not line:
                continue
            if re.match(r"^\[(?:\d{1,2}:\d{2})(?:[.]\d{1,3})?]", line):
                valid.append(line)
        if not valid:
            return {"ok": False, "error": "У этой записи нет синхронизированных временных меток."}
        cfg = self._inst() / "config"
        cfg.mkdir(parents=True, exist_ok=True)
        try:
            target = cfg / "borshvisual-lyrics.lrc"
            tmp = target.with_suffix(".lrc.tmp")
            tmp.write_text("\n".join(valid) + "\n", encoding="utf-8")
            tmp.replace(target)
            meta = cfg / "borshvisual-lyrics.json"
            meta.write_text(json.dumps({"track": track, "artist": artist}, ensure_ascii=False), encoding="utf-8")
            return {"ok": True, "track": track, "artist": artist, "lines": len(valid)}
        except OSError as exc:
            return {"ok": False, "error": str(exc)[:160]}

    # ── пути ──
    def _mc(self) -> Path:
        return Path(mll.utils.get_minecraft_directory())

    def _inst(self) -> Path:
        return self._mc() / "borsh"

    def _current_name(self) -> str:
        if self.cfg.get("auth_mode") == "microsoft" and self.cfg.get("microsoft_name"):
            return str(self.cfg["microsoft_name"])
        return str(self.cfg.get("nick", "Player"))

    def _servers_file(self, directory: Path) -> Path:
        return directory / "servers.dat"

    @staticmethod
    def _file_hash(path: Path) -> str:
        h = hashlib.sha256()
        with path.open("rb") as f:
            for block in iter(lambda: f.read(1024 * 1024), b""):
                h.update(block)
        return h.hexdigest()

    def _copy_servers_file(self, source: Path, target: Path) -> None:
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists() and self._file_hash(source) == self._file_hash(target):
            return
        if target.exists():
            backup = target.with_name("servers.dat.pre-borsh-sync.bak")
            if not backup.exists():
                shutil.copy2(target, backup)
        tmp = target.with_name(target.name + ".borsh-sync.tmp")
        shutil.copy2(source, tmp)
        os.replace(tmp, target)

    def _saves_dir(self, directory: Path) -> Path:
        return directory / "saves"

    @staticmethod
    def _world_latest_mtime(world: Path) -> int:
        latest = 0
        for base, dirs, files in os.walk(world):
            dirs[:] = [d for d in dirs if d != ".borsh-backups"]
            for name in files:
                if name == "session.lock" or name.endswith(".tmp"):
                    continue
                try:
                    latest = max(latest, (Path(base) / name).stat().st_mtime_ns)
                except OSError:
                    pass
        return latest

    @staticmethod
    def _world_fingerprint(world: Path) -> str:
        h = hashlib.sha256()
        for base, dirs, files in os.walk(world):
            dirs.sort(); files.sort()
            for name in files:
                if name == "session.lock" or name.endswith(".tmp"):
                    continue
                path = Path(base) / name
                try:
                    st = path.stat()
                    h.update(str(path.relative_to(world)).replace("\\", "/").encode("utf-8"))
                    h.update(f"{st.st_size}:{st.st_mtime_ns}".encode("ascii"))
                except OSError:
                    continue
        return h.hexdigest()

    @staticmethod
    def _world_copy_ignore(directory, names):
        return {name for name in names if name == "session.lock" or name.endswith(".tmp")}

    def _copy_world(self, source: Path, target: Path) -> None:
        target.parent.mkdir(parents=True, exist_ok=True)
        temp = target.parent / ("." + target.name + ".borsh-sync-" + uuid.uuid4().hex)
        backup_root = target.parent / ".borsh-backups"
        backup = None
        try:
            shutil.copytree(source, temp, ignore=self._world_copy_ignore, copy_function=shutil.copy2)
            if target.exists():
                backup_root.mkdir(parents=True, exist_ok=True)
                stamp = time.strftime("%Y%m%d-%H%M%S")
                backup = backup_root / (target.name + "-" + stamp + "-" + uuid.uuid4().hex[:6])
                os.replace(target, backup)
            os.replace(temp, target)
        except Exception:
            if temp.exists():
                shutil.rmtree(temp, ignore_errors=True)
            if backup is not None and backup.exists() and not target.exists():
                os.replace(backup, target)
            raise

    def _sync_saves(self, phase="before launch") -> dict:
        """Keep every singleplayer save available to both launchers without deleting worlds.

        Newer world data wins. Conflicts are backed up under saves/.borsh-backups before
        replacing anything. On equal timestamps, Legacy wins before launch and Borsh wins
        after the Borsh game exits.
        """
        vanilla = self._saves_dir(self._mc())
        borsh = self._saves_dir(self._inst())
        vanilla.mkdir(parents=True, exist_ok=True)
        borsh.mkdir(parents=True, exist_ok=True)
        names = set()
        for folder in (vanilla, borsh):
            try:
                names.update(p.name for p in folder.iterdir() if p.is_dir() and (p / "level.dat").is_file())
            except OSError as e:
                log("world scan failed", folder, e)
        copied = 0
        conflicts = 0
        for name in sorted(names, key=str.casefold):
            v, b = vanilla / name, borsh / name
            try:
                if v.exists() and not b.exists():
                    self._copy_world(v, b); copied += 1; continue
                if b.exists() and not v.exists():
                    self._copy_world(b, v); copied += 1; continue
                if not v.exists() or not b.exists():
                    continue
                vt, bt = self._world_latest_mtime(v), self._world_latest_mtime(b)
                if vt == bt and self._world_fingerprint(v) == self._world_fingerprint(b):
                    continue
                if vt > bt:
                    source, target = v, b
                elif bt > vt:
                    source, target = b, v
                else:
                    source, target = (v, b) if str(phase).startswith("before") else (b, v)
                self._copy_world(source, target)
                copied += 1; conflicts += 1
                log("world save synced", name, source.parent, "->", target.parent, phase)
            except Exception as e:
                log("world save sync failed", name, phase, repr(e))
        result = {"copied": copied, "conflicts": conflicts, "worlds": len(names)}
        log("world saves sync", phase, result)
        return result

    def _sync_servers_dat(self, phase="before launch") -> str:
        """Keep the shared vanilla .minecraft server list and Borsh instance list in sync.

        Newer file wins. Copies are atomic and the overwritten destination gets one backup.
        This preserves the isolated Borsh game directory while sharing saved servers with
        the default Minecraft directory used by Legacy Launcher.
        """
        mc, inst = self._mc(), self._inst()
        vanilla, borsh = self._servers_file(mc), self._servers_file(inst)
        mc.mkdir(parents=True, exist_ok=True)
        inst.mkdir(parents=True, exist_ok=True)
        if vanilla.exists() and not borsh.exists():
            self._copy_servers_file(vanilla, borsh)
            log("servers.dat synced vanilla -> borsh", phase)
            return "vanilla-to-borsh"
        if borsh.exists() and not vanilla.exists():
            self._copy_servers_file(borsh, vanilla)
            log("servers.dat synced borsh -> vanilla", phase)
            return "borsh-to-vanilla"
        if not vanilla.exists() and not borsh.exists():
            log("servers.dat not found in either game directory", phase)
            return "not-found"
        try:
            v_ns, b_ns = vanilla.stat().st_mtime_ns, borsh.stat().st_mtime_ns
            if v_ns > b_ns:
                self._copy_servers_file(vanilla, borsh)
                log("servers.dat newer in vanilla directory; copied to Borsh", phase)
                return "vanilla-to-borsh"
            if b_ns > v_ns:
                self._copy_servers_file(borsh, vanilla)
                log("servers.dat newer in Borsh directory; copied to vanilla", phase)
                return "borsh-to-vanilla"
            if self._file_hash(vanilla) == self._file_hash(borsh):
                return "already-synced"
            # Filesystems with coarse timestamp precision can give both copies the same
            # mtime. Before launch, Legacy's default list is authoritative; after exit,
            # the Borsh game directory is authoritative because that is where it wrote.
            source, target = (vanilla, borsh) if str(phase).startswith("before") else (borsh, vanilla)
            self._copy_servers_file(source, target)
            log("servers.dat had equal timestamps; synced", source.parent, "->", target.parent, phase)
            return "vanilla-to-borsh" if source == vanilla else "borsh-to-vanilla"
        except OSError as e:
            log("servers.dat sync failed", phase, e)
            return "error"

    @staticmethod
    def _dpapi_transform(data: bytes, decrypt=False, entropy_label=b"BorshLauncher-Microsoft-Refresh-v1") -> bytes:
        """Protect refresh tokens with Windows DPAPI, bound to the current Windows user."""
        if os.name != "nt":
            raise RuntimeError("Microsoft-токены защищаются Windows DPAPI; запусти лаунчер в Windows.")
        import ctypes
        from ctypes import wintypes
        class DATA_BLOB(ctypes.Structure):
            _fields_ = [("cbData", wintypes.DWORD), ("pbData", ctypes.POINTER(ctypes.c_ubyte))]
        crypt32 = ctypes.WinDLL("crypt32", use_last_error=True)
        kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
        raw = ctypes.create_string_buffer(data)
        in_blob = DATA_BLOB(len(data), ctypes.cast(raw, ctypes.POINTER(ctypes.c_ubyte)))
        out_blob = DATA_BLOB()
        entropy_raw = ctypes.create_string_buffer(entropy_label)
        entropy = DATA_BLOB(len(entropy_label), ctypes.cast(entropy_raw, ctypes.POINTER(ctypes.c_ubyte)))
        if decrypt:
            ok = crypt32.CryptUnprotectData(ctypes.byref(in_blob), None, ctypes.byref(entropy), None, None, 1, ctypes.byref(out_blob))
        else:
            ok = crypt32.CryptProtectData(ctypes.byref(in_blob), "Borsh Launcher Microsoft refresh token", ctypes.byref(entropy), None, None, 1, ctypes.byref(out_blob))
        if not ok:
            raise ctypes.WinError(ctypes.get_last_error())
        try:
            return ctypes.string_at(out_blob.pbData, out_blob.cbData)
        finally:
            kernel32.LocalFree(out_blob.pbData)

    def _store_refresh_token(self, token: str) -> str:
        protected = self._dpapi_transform(token.encode("utf-8"), decrypt=False)
        return base64.b64encode(protected).decode("ascii")

    def _read_refresh_token(self) -> str:
        value = str(self.cfg.get("microsoft_refresh_token_enc", ""))
        if not value:
            raise RuntimeError("Сессия Microsoft не сохранена. Войди в аккаунт заново.")
        raw = base64.b64decode(value, validate=True)
        return self._dpapi_transform(raw, decrypt=True).decode("utf-8")

    def _microsoft_client_id(self) -> str:
        return str(self.cfg.get("microsoft_client_id") or os.getenv("BORSH_MS_CLIENT_ID", "")).strip()

    def _fabric_id(self) -> str:
        return f"fabric-loader-{LOADER}-{MC}"

    def _friends_file(self) -> Path:
        # gameDirectory у Fabric равен .minecraft/borsh, поэтому это тот же config,
        # который использует Friends.java внутри игры.
        return self._inst() / "config" / "borshfriends.txt"

    def friends(self):
        if not self._account: return {"ok":False,"error":"Сначала войди в аккаунт Borsh."}
        result=self._auth_request("/v1/friends")
        if not result.get("ok"): return result
        entries=result.get("friends",[])
        nicks=[]
        for entry in entries:
            if isinstance(entry,dict): nick=str(entry.get("game_nick") or entry.get("username") or "")
            else: nick=str(entry)
            if NICK_RE.fullmatch(nick) and nick.casefold() not in {x.casefold() for x in nicks}: nicks.append(nick)
        self._write_friends(nicks)
        return {"ok":True,"friends":nicks,"friend_accounts":entries,"friend_code":result.get("friend_code", "")}

    def add_friend(self, code):
        raw=str(code or "").strip().upper()
        if not self._account: return {"ok":False,"error":"Сначала войди в аккаунт Borsh."}
        if not re.fullmatch(r"BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}", raw):
            return {"ok":False,"error":"Нужен персональный код друга вида BV-XXXX-XXXX-XXXX. Игровой ник не является кодом аккаунта."}
        result=self._auth_request("/v1/friends",{"code":raw})
        if result.get("ok"):
            current=self.friends()
            result["friends"]=current.get("friends",[])
            result["added_nick"]=(result.get("friend") or {}).get("game_nick", "")
        return result

    def remove_friend(self, nick):
        nick=str(nick or "").strip()
        if not self._account: return {"ok":False,"error":"Сначала войди в аккаунт Borsh."}
        if not nick: return {"ok":False,"error":"Укажи аккаунт друга."}
        result=self._auth_request("/v1/friends/"+urllib.parse.quote(nick),method="DELETE")
        if result.get("ok"): result["friends"]=self.friends().get("friends",[])
        return result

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
        embedded_meta = mod_jar_metadata(jar) if jar else None
        installed_meta = mod_jar_metadata(mod) if mod.exists() else None
        embedded_hash = mod_file_hash(jar) if jar else ""
        installed_hash = mod_file_hash(mod) if mod.exists() else ""
        extra_borsh_jars = []
        extra_renderer_jars = []
        mods_dir = inst / "mods"
        if mods_dir.exists():
            for candidate in mods_dir.rglob("*.jar"):
                if candidate == mod:
                    continue
                if mod_jar_metadata(candidate):
                    extra_borsh_jars.append(candidate.name)
                if jar_has_conflicting_wearable_renderer(candidate):
                    extra_renderer_jars.append(candidate.name)
        mod_matches = bool(jar and mod.exists() and embedded_hash == installed_hash
                           and not extra_borsh_jars and not extra_renderer_jars)
        return {"installed": {
                    "mc": (mc / "versions" / MC / f"{MC}.json").exists() and (mc / "versions" / MC / f"{MC}.jar").exists(),
                    "fabric": (mc / "versions" / self._fabric_id() / f"{self._fabric_id()}.json").exists(),
                    "fabricapi": (inst / "mods" / f"fabric-api-{FABRIC_API}.jar").exists(),
                    "mod": mod_matches},
                "mod_found": jar is not None,
                "mod_version": embedded_meta["version"] if embedded_meta else "не найден",
                "installed_mod_version": installed_meta["version"] if installed_meta else "не установлен",
                "mod_needs_update": bool(jar and not mod_matches),
                "mod_duplicate_files": extra_borsh_jars,
                "mod_renderer_duplicate_files": extra_renderer_jars,
                "mod_sha256": embedded_hash[:12] if embedded_hash else ""}

    @staticmethod
    def _disable_procedural_wings(cfg_dir: Path):
        """Prevent a stale procedural wing toggle from stacking with the active wearable."""
        path = cfg_dir / "borshvisual-cosmetics.properties"
        try:
            lines = path.read_text(encoding="utf-8").splitlines() if path.exists() else []
            output, found = [], False
            for line in lines:
                if line.strip().startswith("wingsEnabled="):
                    output.append("wingsEnabled=false")
                    found = True
                else:
                    output.append(line)
            if not found:
                output.append("wingsEnabled=false")
            tmp = path.with_suffix(path.suffix + ".tmp")
            tmp.write_text("\n".join(output).rstrip() + "\n", encoding="utf-8")
            os.replace(tmp, path)
        except OSError as e:
            log("procedural wing disable warning", e)

    def _sync_wearable_files(self):
        """Normalize the shared wearable slot and mirror it to the active Minecraft instance."""
        try:
            model_id = max(0, min(9999, int(self.cfg.get("model_cosmetic", 0) or 0)))
            pet_id = max(0, min(7, int(self.cfg.get("pet", 0) or 0)))
            cosmetic_id = max(0, min(5, int(self.cfg.get("cosmetic", 0) or 0)))
            # Priority for old mixed configs: imported 3D model, then legacy effect, then pet.
            if model_id > 0:
                pet_id = cosmetic_id = 0
            elif cosmetic_id > 0:
                pet_id = 0
            self.cfg["model_cosmetic"] = model_id
            self.cfg["pet"] = pet_id
            self.cfg["cosmetic"] = cosmetic_id
            cfg_dir = self._inst() / "config"
            cfg_dir.mkdir(parents=True, exist_ok=True)
            # A selected pet/effect/3D model owns the wearable slot. With an empty
            # slot, preserve the user's in-game procedural-wing preference.
            if model_id > 0 or pet_id > 0 or cosmetic_id > 0:
                self._disable_procedural_wings(cfg_dir)
            if model_id > 0:
                result = self.set_model_cosmetic(model_id)
                if not result.get("ok"):
                    log("stored 3D wearable could not be restored; clearing", model_id, result.get("error", ""))
                    self.cfg["model_cosmetic"] = 0
                    (cfg_dir / "borshvisual-model-cosmetic.json").unlink(missing_ok=True)
                    model_id = 0
            else:
                (cfg_dir / "borshvisual-model-cosmetic.json").unlink(missing_ok=True)
            (cfg_dir / "borshpet.txt").write_text(str(pet_id), encoding="utf-8")
            (cfg_dir / "borshcosmetic.txt").write_text(str(cosmetic_id), encoding="utf-8")
            self.cfg.save()
        except Exception as e:
            log("wearable slot sync failed", type(e).__name__, str(e)[:180])

    def init(self):
        self._sync_wearable_files()
        c, mc = self.cfg, self._mc()
        st = self.status()
        return {"version": APP_VERSION, "nick": self._current_name(), "pet": c["pet"], "cosmetic": c.get("cosmetic", 0), "model_cosmetic": c.get("model_cosmetic", 0), "kill_effect": c.get("kill_effect", ""), "ram": c["ram"], "playtime": c["playtime"],
                "skin": data_url(self._skin_bytes()), "model": c["skin_model"],
                "mc_dir": str(mc), "inst_dir": str(self._inst()), "mc_found": mc.exists(),
                "mc_version": MC, "fabric_version": LOADER, "fabric_api": FABRIC_API,
                "auth": self.microsoft_auth_status(), "account_status": self.account_status(), **st}

    # ── настройки ──
    def set_nick(self, nick):
        nick = str(nick).strip()
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Ник: 3–16 символов, латиница, цифры и _"}
        if self.cfg["premium_name"] and nick.casefold() != self.cfg["premium_name"].casefold():
            # Custom/offline nickname is a different identity; don't reuse an old premium UUID.
            self.cfg["premium_uuid"] = self.cfg["premium_name"] = ""
        self.cfg["nick"] = nick
        self.cfg["auth_mode"] = "offline"
        profiles = self._active_account_profiles() if bool(self._account) else list(self.cfg.get("profiles", []))
        existing = next((n for n in profiles if str(n).casefold() == nick.casefold()), None)
        if existing is None:
            profiles.append(nick)
        elif existing != nick:
            profiles[profiles.index(existing)] = nick
        self.cfg["profiles"] = profiles
        if bool(self._account):
            self._save_active_account_profiles(profiles)
            active_map = self.cfg.get("account_active_nicks")
            if not isinstance(active_map, dict): active_map = {}
            active_map[self._account] = nick
            self.cfg["account_active_nicks"] = active_map
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить ник в конфигурацию лаунчера"}
        log("active offline profile saved", nick)
        return {"ok": True, "nick": nick, "restart_required": True}

    def profiles(self):
        names = self._active_account_profiles() if bool(self._account) else list(self.cfg.get("profiles", []))
        microsoft_name = str(self.cfg.get("microsoft_name", ""))
        active_microsoft = self.cfg.get("auth_mode") == "microsoft" and bool(microsoft_name)
        rows = [{"nick": n, "active": (not active_microsoft and n.casefold() == self.cfg["nick"].casefold()),
                 "type": "Offline", "profile_type": "offline"} for n in names]
        if microsoft_name:
            rows.insert(0, {"nick": microsoft_name, "active": active_microsoft, "type": "Microsoft",
                            "profile_type": "microsoft"})
        return {"ok": True, "profiles": rows, "borsh_account": self._account or ""}

    def set_microsoft_client_id(self, client_id):
        client_id = str(client_id or "").strip()
        if not re.fullmatch(r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", client_id):
            return {"ok": False, "error": "Нужен Application (client) ID в формате UUID из Microsoft Entra."}
        self.cfg["microsoft_client_id"] = client_id
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить Client ID."}
        return {"ok": True, "client_id": client_id, "auth": self.microsoft_auth_status()}

    def microsoft_auth_status(self):
        signed = bool(self.cfg.get("microsoft_refresh_token_enc") and self.cfg.get("microsoft_name") and self.cfg.get("microsoft_uuid"))
        return {"configured": bool(self._microsoft_client_id()), "signed_in": signed,
                "active": self.cfg.get("auth_mode") == "microsoft" and signed,
                "name": str(self.cfg.get("microsoft_name", "")),
                "client_id": self._microsoft_client_id(),
                "type": "Microsoft" if self.cfg.get("auth_mode") == "microsoft" and signed else "Offline"}

    def login_microsoft(self):
        client_id = self._microsoft_client_id()
        if not client_id:
            return {"ok": False, "error": "Сначала укажи Application (client) ID своего Microsoft OAuth-приложения. Пароль Microsoft в лаунчер вводить нельзя."}
        try:
            from minecraft_launcher_lib import microsoft_account
            redirect_uri = "http://localhost:8765"
            login_url, state, verifier = microsoft_account.get_secure_login_data(client_id, redirect_uri)
            class CallbackHandler(http.server.BaseHTTPRequestHandler):
                def do_GET(handler_self):
                    if handler_self.client_address[0] not in ("127.0.0.1", "::1"):
                        handler_self.send_error(403); return
                    self.server_callback_url = redirect_uri + handler_self.path
                    body = ("<!doctype html><meta charset='utf-8'><title>Borsh Launcher</title>"
                            "<body style='background:#111;color:#eee;font:16px sans-serif;padding:40px'>"
                            "<h2>Microsoft-вход получен</h2><p>Можно закрыть это окно и вернуться в Borsh Launcher.</p></body>").encode("utf-8")
                    handler_self.send_response(200); handler_self.send_header("Content-Type", "text/html; charset=utf-8")
                    handler_self.send_header("Content-Length", str(len(body))); handler_self.send_header("Cache-Control", "no-store")
                    handler_self.end_headers(); handler_self.wfile.write(body)
                def log_message(handler_self, fmt, *args):
                    return
            try:
                server = http.server.HTTPServer(("localhost", 8765), CallbackHandler)
            except OSError as e:
                return {"ok": False, "error": f"Не удалось открыть локальный порт входа 8765: {e}. Закрой другой экземпляр лаунчера и повтори."}
            server.timeout = 0.5
            self.server_callback_url = None
            try:
                webbrowser.open(login_url)
                deadline = time.time() + 240
                while time.time() < deadline and self.server_callback_url is None:
                    server.handle_request()
            finally:
                server.server_close()
            if not self.server_callback_url:
                return {"ok": False, "error": "Время ожидания входа истекло. Попробуй ещё раз."}
            code = microsoft_account.parse_auth_code_url(self.server_callback_url, state)
            # minecraft-launcher-lib 8.x API (PKCE verifier included).
            result = microsoft_account.complete_login(client_id, redirect_uri, code, verifier)
            name, player_id, refresh = str(result.get("name", "")), str(result.get("id", "")), str(result.get("refresh_token", ""))
            if not NICK_RE.fullmatch(name) or not player_id or not refresh or not result.get("access_token"):
                raise RuntimeError("Microsoft не вернул полноценный профиль Minecraft. Проверь, что у аккаунта есть Minecraft Java Edition.")
            self.cfg["microsoft_name"] = name
            self.cfg["microsoft_uuid"] = player_id
            self.cfg["microsoft_refresh_token_enc"] = self._store_refresh_token(refresh)
            self.cfg["auth_mode"] = "microsoft"
            if not self.cfg.save():
                raise RuntimeError("Не удалось безопасно сохранить Microsoft-сессию.")
            log("Microsoft account authenticated", name, player_id)
            return {"ok": True, "nick": name, "auth": self.microsoft_auth_status(), **self.profiles()}
        except Exception as e:
            msg = str(e)
            log("Microsoft login failed", type(e).__name__, msg)
            if "AzureAppNotPermitted" in type(e).__name__ or "403" in msg:
                msg = "Microsoft не разрешил этому OAuth-приложению доступ к Minecraft API. Для новых приложений требуется одобрение Microsoft."
            return {"ok": False, "error": msg or type(e).__name__}

    def use_microsoft_account(self):
        if not self.microsoft_auth_status()["signed_in"]:
            return {"ok": False, "error": "Сначала войди в Microsoft-аккаунт."}
        self.cfg["auth_mode"] = "microsoft"
        self.cfg.save()
        return {"ok": True, "nick": self._current_name(), **self.profiles()}

    def logout_microsoft(self):
        self.cfg["auth_mode"] = "offline"
        self.cfg["microsoft_name"] = ""
        self.cfg["microsoft_uuid"] = ""
        self.cfg["microsoft_refresh_token_enc"] = ""
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить выход из аккаунта."}
        return {"ok": True, "nick": self.cfg["nick"], **self.profiles()}

    def _refresh_microsoft_session(self):
        from minecraft_launcher_lib import microsoft_account
        if not self.microsoft_auth_status()["signed_in"]:
            raise RuntimeError("Microsoft-аккаунт не подключён. Открой вкладку Аккаунты и войди заново.")
        client_id = self._microsoft_client_id()
        if not client_id:
            raise RuntimeError("Microsoft Client ID не настроен.")
        refresh = self._read_refresh_token()
        # minecraft-launcher-lib 8.x exposes the compact two-argument refresh API.
        result = microsoft_account.complete_refresh(client_id, refresh)
        new_refresh = result.get("refresh_token") or refresh
        name, player_id = str(result.get("name", "")), str(result.get("id", ""))
        if not name or not player_id or not result.get("access_token"):
            raise RuntimeError("Microsoft вернул неполную игровую сессию. Войди заново.")
        self.cfg["microsoft_name"], self.cfg["microsoft_uuid"] = name, player_id
        self.cfg["microsoft_refresh_token_enc"] = self._store_refresh_token(new_refresh)
        self.cfg.save()
        return {"name": name, "uuid": player_id, "token": str(result["access_token"])}

    def add_profile(self, nick):
        nick = str(nick).strip()
        if not self._account:
            return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Ник: 3–16 символов, латиница, цифры и _"}
        profiles = self._active_account_profiles()
        if any(n.casefold() == nick.casefold() for n in profiles):
            return {"ok": False, "error": "Игровой профиль с таким ником уже есть в этом аккаунте."}
        profiles.append(nick)
        self._save_active_account_profiles(profiles)
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить игровой профиль."}
        return self.profiles()

    def select_profile(self, nick):
        nick = str(nick).strip()
        profiles = self._active_account_profiles() if bool(self._account) else list(self.cfg.get("profiles", []))
        found = next((n for n in profiles if str(n).casefold() == nick.casefold()), None)
        if not found:
            return {"ok": False, "error": "Профиль не найден в текущем аккаунте."}
        if bool(self._account):
            active_map = self.cfg.get("account_active_nicks")
            if not isinstance(active_map, dict): active_map = {}
            active_map[self._account] = found
            self.cfg["account_active_nicks"] = active_map
        self.cfg["nick"] = found
        if self._account:
            self._auth_request("/v1/me/profile", {"game_nick": found}, method="POST")
        self.cfg["auth_mode"] = "offline"
        self.cfg["premium_name"] = self.cfg["premium_uuid"] = ""
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить выбранный профиль"}
        log("active offline profile selected", self._account or "legacy", found)
        return {"ok": True, "nick": found, "restart_required": True, **self.profiles()}

    def remove_profile(self, nick):
        nick = str(nick).strip()
        profiles = self._active_account_profiles() if bool(self._account) else list(self.cfg.get("profiles", []))
        if nick.casefold() == self.cfg["nick"].casefold():
            return {"ok": False, "error": "Нельзя удалить активный профиль"}
        updated = [n for n in profiles if n.casefold() != nick.casefold()]
        if len(updated) == len(profiles):
            return {"ok": False, "error": "Профиль не найден"}
        self._save_active_account_profiles(updated)
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить список профилей."}
        return self.profiles()

    def set_pet(self, i):
        i = max(0, min(7, int(i)))
        if i > 0:
            self.cfg["model_cosmetic"] = 0
            self.cfg["cosmetic"] = 0
            try:
                cfg_dir = self._inst() / "config"
                cfg_dir.mkdir(parents=True, exist_ok=True)
                (cfg_dir / "borshvisual-model-cosmetic.json").unlink(missing_ok=True)
                self._disable_procedural_wings(cfg_dir)
                (cfg_dir / "borshcosmetic.txt").write_text("0", encoding="utf-8")
                (cfg_dir / "borshpet.txt").write_text(str(i), encoding="utf-8")
            except OSError as e:
                log("legacy pet slot sync warning", e)
        else:
            try:
                (self._inst() / "config" / "borshpet.txt").write_text("0", encoding="utf-8")
            except OSError as e:
                log("pet slot sync warning", e)
        self.cfg["pet"] = i
        self.cfg.save()
        return True

    def set_cosmetic(self, i):
        i = max(0, min(5, int(i)))
        if i > 0:
            self.cfg["model_cosmetic"] = 0
            self.cfg["pet"] = 0
            try:
                cfg_dir = self._inst() / "config"
                cfg_dir.mkdir(parents=True, exist_ok=True)
                (cfg_dir / "borshvisual-model-cosmetic.json").unlink(missing_ok=True)
                self._disable_procedural_wings(cfg_dir)
                (cfg_dir / "borshpet.txt").write_text("0", encoding="utf-8")
                (cfg_dir / "borshcosmetic.txt").write_text(str(i), encoding="utf-8")
            except OSError as e:
                log("legacy cosmetic slot sync warning", e)
        else:
            try:
                (self._inst() / "config" / "borshcosmetic.txt").write_text("0", encoding="utf-8")
            except OSError as e:
                log("cosmetic slot sync warning", e)
        self.cfg["cosmetic"] = i
        self.cfg.save()
        return True

    def set_model_cosmetic(self, cosmetic_id):
        """Equip exactly one imported 3D cosmetic; a new item replaces the previous one."""
        try:
            cosmetic_id = max(0, min(9999, int(cosmetic_id)))
            cfg_dir = self._inst() / "config"
            cfg_dir.mkdir(parents=True, exist_ok=True)
            target = cfg_dir / "borshvisual-model-cosmetic.json"
            mods_dir = self._inst() / "mods"
            quarantined = quarantine_conflicting_wearable_renderers(
                mods_dir, self._inst() / ".borsh-backups" / "old-mods",
                keep=mods_dir / "borshvisual.jar", release_tag="v25.10")
            if cosmetic_id == 0:
                self.cfg["model_cosmetic"] = 0
                self.cfg["pet"] = 0
                self.cfg["cosmetic"] = 0
                target.unlink(missing_ok=True)
                self._disable_procedural_wings(cfg_dir)
                try:
                    (cfg_dir / "borshpet.txt").write_text("0", encoding="utf-8")
                    (cfg_dir / "borshcosmetic.txt").write_text("0", encoding="utf-8")
                except OSError as write_error:
                    log("wearable clear sync warning", write_error)
                if not self.cfg.save():
                    return {"ok": False, "error": "Не удалось сохранить снятие косметики."}
                log("3D model cosmetic cleared")
                return {"ok": True, "id": 0, "cleared": True,
                        "quarantined_renderers": quarantined, "restart_required": bool(quarantined)}

            catalog_file = WEB / "assets" / "cosmetics" / "pulse-model-catalog.json"
            catalog = json.loads(catalog_file.read_text(encoding="utf-8"))
            item = next((x for x in catalog.get("items", []) if int(x.get("id", -1)) == cosmetic_id), None)
            if not item or not isinstance(item.get("model_json"), dict):
                return {"ok": False, "error": "3D-модель не найдена в каталоге лаунчера."}
            payload = {"id": cosmetic_id, "selection_nonce": uuid.uuid4().hex,
                       "type": item.get("type", ""), "name": item.get("name", ""), "model_json": item["model_json"]}
            write_wearable_selection(target, payload)

            # The imported 3D item is the only equipped cosmetic. Clear legacy pet/effect
            # selections so they cannot stack into extra antlers, wings or floating pets.
            self._disable_procedural_wings(cfg_dir)
            self.cfg["model_cosmetic"] = cosmetic_id
            self.cfg["pet"] = 0
            self.cfg["cosmetic"] = 0
            try:
                (cfg_dir / "borshpet.txt").write_text("0", encoding="utf-8")
                (cfg_dir / "borshcosmetic.txt").write_text("0", encoding="utf-8")
            except OSError as write_error:
                log("legacy cosmetic reset warning", write_error)
            if not self.cfg.save():
                target.unlink(missing_ok=True)
                return {"ok": False, "error": "Не удалось сохранить выбор косметики в лаунчере."}
            log("single 3D model cosmetic selected", cosmetic_id, item.get("name", ""))
            return {"ok": True, "id": cosmetic_id, "name": item.get("name", ""), "path": str(target),
                    "replaced_previous": True, "quarantined_renderers": quarantined,
                    "restart_required": bool(quarantined)}
        except Exception as e:
            log("3D model cosmetic selection failed", e)
            return {"ok": False, "error": str(e)}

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

    def _export_account_to_game(self):
        cfg_dir=self._inst()/"config"; cfg_dir.mkdir(parents=True,exist_ok=True)
        friends=self.friends() if self._account else {"friends":[]}
        game_session=self.create_game_token() if self._account else {"ok":False}
        data={"apiUrl":self._api_base(),"accessToken":game_session.get("access_token", "") if game_session.get("ok") else "",
              "username":self._account or "", "gameNick":self._current_name(),
              "friendCode":friends.get("friend_code", "") if friends.get("ok") else "",
              "tokenExpiresIn":game_session.get("expires_in", 0) if game_session.get("ok") else 0}
        if self._account:
            self._auth_request("/v1/me/profile", {"game_nick": self._current_name()}, method="POST")
        target=cfg_dir/"borshvisual-account.json"; tmp=target.with_suffix(".tmp")
        tmp.write_text(json.dumps(data,ensure_ascii=False),encoding="utf-8")
        try: os.chmod(tmp, 0o600)
        except OSError: pass
        os.replace(tmp,target)
        names=friends.get("friends",[]) if friends.get("ok") else []
        self._write_friends(names)

    # ── запуск игры ──
    def _emit(self, **evt):
        try:
            self._window.evaluate_js("window.onLaunchEvent && window.onLaunchEvent(%s)" % json.dumps(evt))
        except Exception as e:                                   # окно могли закрыть
            log("emit failed", e)

    def launch(self):
        if not self._account:
            return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
        account_check = self.account_status()
        if not account_check.get("authenticated"):
            return {"ok": False, "error": account_check.get("error") or "Сессия Borsh истекла. Войди снова."}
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
            self._sync_servers_dat("before launch")
            self._sync_saves("before launch")
            self._export_account_to_game()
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
            # One renderer owns the wearable slot. Quarantine competing Pulse/old-Borsh
            # JARs before the new JVM starts; this also runs during live item selection,
            # but a running JVM needs a restart to unload already-defined renderer classes.
            quarantine_conflicting_wearable_renderers(
                inst / "mods", inst / ".borsh-backups" / "old-mods",
                keep=dst, release_tag="pre-v25.8")
            if not dst.exists() or mod_file_hash(dst) != mod_file_hash(jar):
                tmp = dst.with_name(dst.name + ".part")
                shutil.copyfile(jar, tmp)
                tmp.replace(dst)
            embedded_meta = mod_jar_metadata(jar)
            installed_meta = mod_jar_metadata(dst)
            if not embedded_meta or not installed_meta or embedded_meta["version"] != installed_meta["version"] or mod_file_hash(dst) != mod_file_hash(jar):
                raise RuntimeError("Не удалось установить актуальный Borsh Visual из комплекта этого лаунчера.")
            log("Borsh mod installed", embedded_meta["version"], mod_file_hash(dst)[:12])

            # 5) настройки для мода (питомец и косметика) и русский язык по умолчанию
            (inst / "config" / "borshpet.txt").write_text(str(self.cfg["pet"]), encoding="utf-8")
            (inst / "config" / "borshcosmetic.txt").write_text(str(max(0, min(5, int(self.cfg.get("cosmetic", 0))))), encoding="utf-8")
            selected_model = int(self.cfg.get("model_cosmetic", 0) or 0)
            if selected_model:
                model_result = self.set_model_cosmetic(selected_model)
                if not model_result.get("ok"):
                    raise RuntimeError("Не удалось применить 3D-косметику: " + model_result.get("error", "unknown error"))
            else:
                (inst / "config" / "borshvisual-model-cosmetic.json").unlink(missing_ok=True)
            (inst / "config" / "borshkillfx.txt").write_text(str(self.cfg.get("kill_effect", "")), encoding="utf-8")
            (inst / "config" / "borsh-discord-app.txt").write_text(str(self.cfg.get("discord_app_id", "")).strip(), encoding="utf-8")
            if not (inst / "options.txt").exists():
                (inst / "options.txt").write_text("lang:ru_ru\n", encoding="utf-8")

            # 6) команда запуска
            # Read the active profile immediately before command creation. The Minecraft
            # session name is fixed at startup; changing it in the launcher applies next run.
            nick = str(self.cfg.get("nick", "")).strip()
            if not NICK_RE.fullmatch(nick):
                raise ValueError("Сначала задай игровой ник (3–16 символов: A–Z, 0–9, _).")
            session = None
            if self.cfg.get("auth_mode") == "microsoft":
                try:
                    session = self._refresh_microsoft_session()
                except Exception as e:
                    raise RuntimeError("Не удалось обновить Microsoft-сессию. Открой Аккаунты → Войти через Microsoft. " + str(e)) from e
                nick = session["name"]
                player_uuid = session["uuid"]
                access_token = session["token"]
            else:
                player_uuid = offline_uuid(nick)
                access_token = "0"
            options = {"username": nick, "uuid": player_uuid, "token": access_token,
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
            log("launching Minecraft profile", nick, "uuid", player_uuid, "mode", "microsoft" if session else "offline")
            self._emit(state="progress", text=f"Запускаю: {nick}", pct=98)

            logf = open(inst / "logs" / "borsh-launcher.log", "wb")
            t0 = time.time()
            if self._discord_presence:
                self._discord_presence.set_mode("game")
            proc = subprocess.Popen(cmd, cwd=str(inst), stdout=logf, stderr=subprocess.STDOUT,
                                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
            try:
                from media_session import MediaSessionMonitor
                self._media_monitor = MediaSessionMonitor(inst / "config")
                self._media_monitor.start()
            except Exception as media_exc:
                log("Windows media-session integration unavailable", type(media_exc).__name__, str(media_exc)[:160])
                self._media_monitor = None
            self._emit(state="running")
            threading.Thread(target=self._watch, args=(proc, t0, logf, inst), daemon=True).start()
        except Exception as e:
            if getattr(self, "_discord_presence", None): self._discord_presence.set_mode("launcher")
            log("launch failed", traceback.format_exc())
            self._busy = False
            self._emit(state="error", text=self._human(e))

    def _watch(self, proc, t0, logf, inst):
        code = proc.wait()
        logf.close()
        if getattr(self, "_media_monitor", None):
            try: self._media_monitor.stop()
            except Exception: pass
            self._media_monitor = None
        if getattr(self, "_discord_presence", None): self._discord_presence.set_mode("launcher")
        dur = int(time.time() - t0)
        try:
            self._sync_servers_dat("after game closed")
            self._sync_saves("after game closed")
        except Exception as e:
            log("post-game server sync failed", e)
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
                                resizable=False, frameless=True, easy_drag=False, background_color="#0e0b0c", text_select=False)
    api._window = win
    webview.start(debug="--debug" in sys.argv)


if __name__ == "__main__":
    main()
