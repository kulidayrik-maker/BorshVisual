"""Borsh Launcher — сам находит Minecraft, ставит 1.21.4 + Fabric + Borsh Visual и запускает игру.

Запуск из исходников:  pip install -r requirements.txt  &&  python borsh_launcher.py
"""
import base64, glob, hashlib, hmac, json, os, re, shutil, struct, subprocess, sys, threading, time, traceback, webbrowser, http.server, secrets, zipfile
import urllib.error, urllib.request, urllib.parse, uuid
from pathlib import Path

import minecraft_launcher_lib as mll
from minecraft_launcher_lib import mod_loader, runtime

APP_VERSION = "1.8.1-v23.4"
MOD_BUILD_VERSION = "1.7.5-v23.4"
MC = "1.21.4"
LOADER = "0.16.10"
FABRIC_API = "0.119.2+1.21.4"
FABRIC_API_URL = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{FABRIC_API}/fabric-api-{FABRIC_API}.jar"
UA = f"BorshLauncher/{APP_VERSION}"
NICK_RE = re.compile(r"^[A-Za-z0-9_]{3,16}$")

# Built-in Borsh Visual owner accounts. Only salted PBKDF2 verifiers are shipped;
# plaintext passwords are never written to the repository or launcher config.
ACCOUNT_PBKDF2_ROUNDS = 600_000
BUILTIN_ACCOUNTS = {
    "Yarika": {"salt": "TavMH481ZdayuXsKSzWZLA==", "hash": "fpLHkxsjZYppAKV5mUK4wnRMRJYdyS4ukCT6kQi0rgs="},
    "Artyra": {"salt": "BfqdyqP/hGwy3ad1Pd3+Ng==", "hash": "r3OGvpTeul0KtNd+Sh9qXMIQ+o3eFUxw7hG+t6NZLdk="},
}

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
    DEFAULTS = {"nick": "", "pet": 0, "cosmetic": 0, "kill_effect": "", "ram": 0, "playtime": 0, "skin_model": "auto-detect",
                "premium_name": "", "premium_uuid": "", "profiles": [],
                "auth_mode": "offline", "microsoft_name": "", "microsoft_uuid": "",
                "microsoft_refresh_token_enc": "", "microsoft_client_id": os.getenv("BORSH_MS_CLIENT_ID", ""),
                "account_profiles": {}, "account_active_nicks": {}, "account_password_overrides": {}, "last_borsh_account": ""}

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
        if self.get("auth_mode") not in ("offline", "microsoft"):
            self["auth_mode"] = "offline"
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
        self._account = None

    # ── Borsh owner accounts ──
    def account_status(self):
        name = self._account if self._account in BUILTIN_ACCOUNTS else None
        return {"required": True, "authenticated": bool(name), "username": name or "", "account_count": len(BUILTIN_ACCOUNTS)}

    def _account_password_record(self, username):
        overrides = self.cfg.get("account_password_overrides")
        if isinstance(overrides, dict) and isinstance(overrides.get(username), dict):
            record = overrides[username]
            if record.get("salt") and record.get("hash"):
                return record
        return BUILTIN_ACCOUNTS.get(username)

    def _verify_account_password(self, username, password):
        record = self._account_password_record(username)
        if not record or not password or len(str(password)) > 256:
            return False
        try:
            salt = base64.b64decode(record["salt"], validate=True)
            expected = base64.b64decode(record["hash"], validate=True)
            actual = hashlib.pbkdf2_hmac("sha256", str(password).encode("utf-8"), salt,
                                         ACCOUNT_PBKDF2_ROUNDS, dklen=len(expected))
            return hmac.compare_digest(actual, expected)
        except Exception as e:
            log("account verifier error", type(e).__name__)
            return False

    def change_account_password(self, current_password, new_password):
        if self._account not in BUILTIN_ACCOUNTS:
            return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
        new_password = str(new_password or "")
        if not self._verify_account_password(self._account, current_password):
            return {"ok": False, "error": "Текущий пароль неверный."}
        if len(new_password) < 10 or len(new_password) > 128:
            return {"ok": False, "error": "Новый пароль должен содержать от 10 до 128 символов."}
        salt = secrets.token_bytes(16)
        digest = hashlib.pbkdf2_hmac("sha256", new_password.encode("utf-8"), salt,
                                     ACCOUNT_PBKDF2_ROUNDS, dklen=32)
        overrides = self.cfg.get("account_password_overrides")
        if not isinstance(overrides, dict): overrides = {}
        overrides[self._account] = {"salt": base64.b64encode(salt).decode("ascii"),
                                    "hash": base64.b64encode(digest).decode("ascii")}
        self.cfg["account_password_overrides"] = overrides
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить новый пароль локально."}
        log("Borsh account password changed", self._account)
        return {"ok": True}

    def login_account(self, username, password):
        username = str(username or "").strip()
        password = str(password or "")
        if username not in BUILTIN_ACCOUNTS or not self._verify_account_password(username, password):
            log("Borsh account login rejected", username)
            return {"ok": False, "error": "Неверный аккаунт или пароль."}
        self._account = username
        mapping = self.cfg.get("account_profiles")
        if not isinstance(mapping, dict):
            mapping = {}
        profiles = mapping.get(username)
        if not isinstance(profiles, list) or not profiles:
            profiles = [username]
        clean, seen = [], set()
        for profile in profiles:
            profile = str(profile).strip()
            if NICK_RE.fullmatch(profile) and profile.casefold() not in seen:
                clean.append(profile); seen.add(profile.casefold())
        if not clean:
            clean = [username]
        mapping[username] = clean
        self.cfg["account_profiles"] = mapping
        active_map = self.cfg.get("account_active_nicks")
        if not isinstance(active_map, dict): active_map = {}
        active_nick = str(active_map.get(username, ""))
        if active_nick.casefold() not in {x.casefold() for x in clean}:
            active_nick = clean[0]
        active_map[username] = active_nick
        self.cfg["account_active_nicks"] = active_map
        self.cfg["last_borsh_account"] = username
        self.cfg["profiles"] = clean
        self.cfg["nick"] = active_nick
        microsoft_still_active = (self.cfg.get("auth_mode") == "microsoft" and self.microsoft_auth_status()["signed_in"])
        if not microsoft_still_active:
            self.cfg["auth_mode"] = "offline"
        if not self.cfg.save():
            self._account = None
            return {"ok": False, "error": "Не удалось сохранить профиль аккаунта."}
        log("Borsh account login accepted", username)
        return {"ok": True, "username": username, "nick": self._current_name(), "friend_code": self.friend_code().get("code", "")}

    def logout_account(self):
        old = self._account or ""
        self._account = None
        log("Borsh account logged out", old)
        return {"ok": True}

    def _active_account_profiles(self):
        if self._account not in BUILTIN_ACCOUNTS:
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
        if self._account in BUILTIN_ACCOUNTS:
            mapping = self.cfg.get("account_profiles")
            if not isinstance(mapping, dict): mapping = {}
            mapping[self._account] = clean
            self.cfg["account_profiles"] = mapping
        self.cfg["profiles"] = clean

    @staticmethod
    def _decode_friend_code(code):
        # Base64url payload is case-sensitive; only the checksum is normalized.
        code = str(code or "").strip()
        if code[:4].casefold() == "bv1-":
            code = "BV1-" + code[4:]
        match = re.fullmatch(r"BV1-([A-Za-z0-9_-]+)-([A-Fa-f0-9]{8})", code)
        if not match:
            return None
        payload, checksum = match.groups()
        if not hmac.compare_digest(hashlib.sha256(payload.encode("ascii")).hexdigest()[:8].upper(), checksum.upper()):
            return None
        try:
            raw = base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4))
            data = json.loads(raw.decode("utf-8"))
            account, nick = str(data.get("a", "")), str(data.get("n", ""))
            if account not in BUILTIN_ACCOUNTS or not NICK_RE.fullmatch(nick):
                return None
            return {"account": account, "nick": nick}
        except Exception:
            return None

    def friend_code(self):
        if self._account not in BUILTIN_ACCOUNTS:
            return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
        data = {"a": self._account, "n": self._current_name()}
        raw = json.dumps(data, ensure_ascii=True, separators=(",", ":")).encode("utf-8")
        payload = base64.urlsafe_b64encode(raw).decode("ascii").rstrip("=")
        checksum = hashlib.sha256(payload.encode("ascii")).hexdigest()[:8].upper()
        return {"ok": True, "code": f"BV1-{payload}-{checksum}", "username": self._account, "nick": self._current_name()}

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
    def _dpapi_transform(data: bytes, decrypt=False) -> bytes:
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
        entropy_raw = ctypes.create_string_buffer(b"BorshLauncher-Microsoft-Refresh-v1")
        entropy = DATA_BLOB(len(b"BorshLauncher-Microsoft-Refresh-v1"), ctypes.cast(entropy_raw, ctypes.POINTER(ctypes.c_ubyte)))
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
        raw = str(nick or "").strip()
        token_data = None
        if raw.upper().startswith("BV1-"):
            if self._account not in BUILTIN_ACCOUNTS:
                return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
            token_data = self._decode_friend_code(raw)
            if not token_data:
                return {"ok": False, "error": "Код друга неверный или повреждён. Скопируй его заново."}
            nick = token_data["nick"]
            if token_data["account"] == self._account and nick.casefold() == self._current_name().casefold():
                return {"ok": False, "error": "Нельзя добавить свой собственный код."}
        else:
            nick = raw
        if not NICK_RE.fullmatch(nick):
            return {"ok": False, "error": "Вставь код Borsh (BV1-...) или игровой ник Minecraft."}
        if nick.casefold() == str(self.cfg["nick"]).casefold():
            return {"ok": False, "error": "Нельзя добавить самого себя"}
        current = self.friends()
        if not current["ok"]:
            return current
        if any(n.casefold() == nick.casefold() for n in current["friends"]):
            return {"ok": False, "error": "Этот игрок уже в друзьях"}
        result = self._write_friends(current["friends"] + [nick])
        if result.get("ok"):
            result["added_nick"] = nick
            result["friend_account"] = token_data["account"] if token_data else ""
        return result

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
        embedded_meta = mod_jar_metadata(jar) if jar else None
        installed_meta = mod_jar_metadata(mod) if mod.exists() else None
        embedded_hash = mod_file_hash(jar) if jar else ""
        installed_hash = mod_file_hash(mod) if mod.exists() else ""
        extra_borsh_jars = []
        mods_dir = inst / "mods"
        if mods_dir.exists():
            for candidate in mods_dir.glob("*.jar"):
                if candidate != mod and mod_jar_metadata(candidate):
                    extra_borsh_jars.append(candidate.name)
        mod_matches = bool(jar and mod.exists() and embedded_hash == installed_hash and not extra_borsh_jars)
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
                "mod_sha256": embedded_hash[:12] if embedded_hash else ""}

    def init(self):
        c, mc = self.cfg, self._mc()
        st = self.status()
        return {"version": APP_VERSION, "nick": self._current_name(), "pet": c["pet"], "cosmetic": c.get("cosmetic", 0), "kill_effect": c.get("kill_effect", ""), "ram": c["ram"], "playtime": c["playtime"],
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
        profiles = self._active_account_profiles() if self._account in BUILTIN_ACCOUNTS else list(self.cfg.get("profiles", []))
        existing = next((n for n in profiles if str(n).casefold() == nick.casefold()), None)
        if existing is None:
            profiles.append(nick)
        elif existing != nick:
            profiles[profiles.index(existing)] = nick
        self.cfg["profiles"] = profiles
        if self._account in BUILTIN_ACCOUNTS:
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
        names = self._active_account_profiles() if self._account in BUILTIN_ACCOUNTS else list(self.cfg.get("profiles", []))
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
        if self._account not in BUILTIN_ACCOUNTS:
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
        profiles = self._active_account_profiles() if self._account in BUILTIN_ACCOUNTS else list(self.cfg.get("profiles", []))
        found = next((n for n in profiles if str(n).casefold() == nick.casefold()), None)
        if not found:
            return {"ok": False, "error": "Профиль не найден в текущем аккаунте."}
        if self._account in BUILTIN_ACCOUNTS:
            active_map = self.cfg.get("account_active_nicks")
            if not isinstance(active_map, dict): active_map = {}
            active_map[self._account] = found
            self.cfg["account_active_nicks"] = active_map
        self.cfg["nick"] = found
        self.cfg["auth_mode"] = "offline"
        self.cfg["premium_name"] = self.cfg["premium_uuid"] = ""
        if not self.cfg.save():
            return {"ok": False, "error": "Не удалось сохранить выбранный профиль"}
        log("active offline profile selected", self._account or "legacy", found)
        return {"ok": True, "nick": found, "restart_required": True, **self.profiles()}

    def remove_profile(self, nick):
        nick = str(nick).strip()
        profiles = self._active_account_profiles() if self._account in BUILTIN_ACCOUNTS else list(self.cfg.get("profiles", []))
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
        if self._account not in BUILTIN_ACCOUNTS:
            return {"ok": False, "error": "Сначала войди в аккаунт Borsh."}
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
            # Back up and remove only older/renamed copies of this mod id from /mods.
            backup_dir = inst / ".borsh-backups" / "old-mods"
            for old_jar in (inst / "mods").glob("*.jar"):
                if old_jar != dst and mod_jar_metadata(old_jar):
                    backup_dir.mkdir(parents=True, exist_ok=True)
                    backup = backup_dir / (old_jar.name + ".pre-v23.4")
                    if not backup.exists():
                        shutil.move(str(old_jar), str(backup))
                    else:
                        old_jar.unlink(missing_ok=True)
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
            (inst / "config" / "borshkillfx.txt").write_text(str(self.cfg.get("kill_effect", "")), encoding="utf-8")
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
                                resizable=False, frameless=True, easy_drag=False, background_color="#0b0a14", text_select=False)
    api._window = win
    webview.start(debug="--debug" in sys.argv)


if __name__ == "__main__":
    main()
