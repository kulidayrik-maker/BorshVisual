#!/usr/bin/env python3
"""BorshVisual account API. Standard-library only; deploy behind HTTPS."""
from __future__ import annotations
import base64, hashlib, hmac, json, os, re, secrets, sqlite3, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, unquote, parse_qs

ROOT = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("BORSH_DB_PATH", str(ROOT / "data" / "borsh.sqlite3")))
HOST = os.environ.get("BORSH_HOST", "0.0.0.0")
PORT = int(os.environ.get("PORT", os.environ.get("BORSH_PORT", "8765")))
ADMIN_KEY = os.environ.get("BORSH_ADMIN_KEY", "")
TOKEN_TTL = 30 * 24 * 60 * 60
GAME_TOKEN_TTL = 12 * 60 * 60
PBKDF2_ROUNDS = 600_000
USER_RE = re.compile(r"^[A-Za-z0-9_]{3,16}$")
CODE_RE = re.compile(r"^BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$")

# Verifiers are taken from the previous Borsh owner-account setup; plaintext passwords are never shipped.
SEED_USERS = {
    "Yarika": ("TavMH481ZdayuXsKSzWZLA==", "fpLHkxsjZYppAKV5mUK4wnRMRJYdyS4ukCT6kQi0rgs="),
    "Artyra": ("BfqdyqP/hGwy3ad1Pd3+Ng==", "r3OGvpTeul0KtNd+Sh9qXMIQ+o3eFUxw7hG+t6NZLdk="),
}

def db():
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH, timeout=15)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    return conn

def init_db():
    with db() as c:
        c.executescript("""
        CREATE TABLE IF NOT EXISTS users(
          id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
          salt TEXT NOT NULL, password_hash TEXT NOT NULL, friend_code TEXT NOT NULL UNIQUE,
          game_nick TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, active INTEGER NOT NULL DEFAULT 1
        );
        CREATE TABLE IF NOT EXISTS licenses(
          code_hash TEXT PRIMARY KEY, issued_at INTEGER NOT NULL, used_by TEXT, used_at INTEGER
        );
        CREATE TABLE IF NOT EXISTS sessions(
          token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
          expires_at INTEGER NOT NULL, created_at INTEGER NOT NULL, scope TEXT NOT NULL DEFAULT 'account'
        );
        CREATE TABLE IF NOT EXISTS friendships(
          user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
          friend_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
          created_at INTEGER NOT NULL, PRIMARY KEY(user_id,friend_id), CHECK(user_id <> friend_id)
        );
        CREATE TABLE IF NOT EXISTS presence(
          user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
          server_hash TEXT NOT NULL, player_uuid TEXT NOT NULL, payload TEXT NOT NULL,
          updated_at INTEGER NOT NULL, PRIMARY KEY(user_id,server_hash)
        );
        CREATE INDEX IF NOT EXISTS idx_presence_room ON presence(server_hash,updated_at);
        """)
        # Migrate databases created by v23.3/v23.5 before scoped game tokens existed.
        session_columns = {row[1] for row in c.execute("PRAGMA table_info(sessions)").fetchall()}
        if "scope" not in session_columns:
            c.execute("ALTER TABLE sessions ADD COLUMN scope TEXT NOT NULL DEFAULT 'account'")
        for username, (salt, digest) in SEED_USERS.items():
            row = c.execute("SELECT id FROM users WHERE username=?", (username,)).fetchone()
            if not row:
                c.execute("INSERT INTO users(id,username,salt,password_hash,friend_code,game_nick,created_at) VALUES(?,?,?,?,?,?,?)",
                    (secrets.token_hex(16), username, salt, digest, new_friend_code(c), username, int(time.time())))

def new_friend_code(c):
    alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    while True:
        raw = ''.join(secrets.choice(alphabet) for _ in range(12))
        code = f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:12]}"
        if not c.execute("SELECT 1 FROM users WHERE friend_code=?", (code,)).fetchone():
            return code

def hash_password(password: str, salt: bytes | None = None):
    salt = salt or secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PBKDF2_ROUNDS, dklen=32)
    return base64.b64encode(salt).decode(), base64.b64encode(digest).decode()

def verify_password(password, salt64, digest64):
    try:
        salt, expected = base64.b64decode(salt64, validate=True), base64.b64decode(digest64, validate=True)
        actual = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PBKDF2_ROUNDS, dklen=len(expected))
        return hmac.compare_digest(actual, expected)
    except Exception:
        return False

def hash_token(token):
    return hashlib.sha256(token.encode("ascii")).hexdigest()

def issue_session(c, user_id, scope="account", ttl=TOKEN_TTL):
    token = secrets.token_urlsafe(36)
    now = int(time.time())
    c.execute("INSERT INTO sessions(token_hash,user_id,expires_at,created_at,scope) VALUES(?,?,?,?,?)",
              (hash_token(token), user_id, now + ttl, now, scope))
    return token

def add_license(c, code):
    code = str(code).strip().upper()
    if not CODE_RE.fullmatch(code):
        raise ValueError("Invalid license code format")
    c.execute("INSERT INTO licenses(code_hash,issued_at) VALUES(?,?)", (hashlib.sha256(code.encode()).hexdigest(), int(time.time())))

def cleanup(c):
    now = int(time.time())
    c.execute("DELETE FROM sessions WHERE expires_at < ?", (now,))
    c.execute("DELETE FROM presence WHERE updated_at < ?", (now - 45,))

def json_bytes(obj):
    return json.dumps(obj, ensure_ascii=False, separators=(",", ":")).encode("utf-8")

class Handler(BaseHTTPRequestHandler):
    server_version = "BorshAccountAPI/1.0"
    def log_message(self, fmt, *args):
        # Never log Authorization headers or request bodies.
        print("[%s] %s" % (self.log_date_time_string(), fmt % args))

    def reply(self, status, data):
        raw = json_bytes(data)
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def body(self):
        length = int(self.headers.get("Content-Length", "0"))
        if length < 0 or length > 65536:
            raise ValueError("Request body too large")
        raw = self.rfile.read(length) if length else b"{}"
        obj = json.loads(raw.decode("utf-8"))
        if not isinstance(obj, dict):
            raise ValueError("JSON object required")
        return obj

    def auth_user(self, c):
        h = self.headers.get("Authorization", "")
        if not h.startswith("Bearer "):
            return None
        token = h[7:].strip()
        if len(token) < 30:
            return None
        row = c.execute("SELECT u.*, s.scope AS token_scope FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>? AND u.active=1",
                        (hash_token(token), int(time.time()))).fetchone()
        return row

    def do_GET(self):
        try:
            parsed = urlparse(self.path); path = parsed.path.rstrip("/") or "/"
            if path == "/health":
                return self.reply(200, {"ok": True, "service": "BorshVisual Accounts", "api": 1})
            with db() as c:
                cleanup(c)
                user = self.auth_user(c)
                if path == "/v1/me":
                    if not user or user["token_scope"] != "account": return self.reply(401, {"ok": False, "error": "Сессия аккаунта истекла. Войди снова."})
                    return self.reply(200, {"ok": True, "user": self.public_user(user)})
                if path == "/v1/friends":
                    if not user: return self.reply(401, {"ok": False, "error": "Требуется вход"})
                    rows = c.execute("SELECT u.username,u.game_nick,u.friend_code FROM friendships f JOIN users u ON u.id=f.friend_id WHERE f.user_id=? ORDER BY u.username COLLATE NOCASE", (user["id"],)).fetchall()
                    return self.reply(200, {"ok": True, "friends": [dict(r) for r in rows], "friend_code": user["friend_code"]})
                if path.startswith("/v1/presence/"):
                    if not user or user["token_scope"] not in ("account", "game"): return self.reply(401, {"ok": False, "error": "Требуется активная сессия Borsh"})
                    server_hash = path.split("/", 3)[-1]
                    if not re.fullmatch(r"[a-f0-9]{16,64}", server_hash): return self.reply(400, {"ok": False, "error": "Invalid server hash"})
                    rows = c.execute("SELECT p.user_id,p.player_uuid,p.payload,p.updated_at,u.username,u.game_nick FROM presence p JOIN users u ON u.id=p.user_id WHERE p.server_hash=? AND p.updated_at>?", (server_hash, int(time.time())-45)).fetchall()
                    result = {}
                    for row in rows:
                        if row["user_id"] == user["id"]: continue
                        try: payload = json.loads(row["payload"])
                        except ValueError: continue
                        payload["h"] = row["updated_at"]
                        payload["n"] = row["game_nick"] or row["username"]
                        result[row["player_uuid"]] = payload
                    return self.reply(200, {"ok": True, "players": result})
            return self.reply(404, {"ok": False, "error": "Not found"})
        except Exception as e:
            return self.reply(400, {"ok": False, "error": str(e)[:180]})

    @staticmethod
    def public_user(row):
        return {"id": row["id"], "username": row["username"], "friend_code": row["friend_code"], "game_nick": row["game_nick"]}

    def do_POST(self):
        try:
            parsed = urlparse(self.path); path = parsed.path.rstrip("/")
            data = self.body()
            with db() as c:
                cleanup(c)
                if path == "/v1/register":
                    username = str(data.get("username", "")).strip()
                    password = str(data.get("password", ""))
                    license_code = str(data.get("license_code", "")).strip().upper()
                    if not USER_RE.fullmatch(username): return self.reply(400, {"ok": False, "error": "Ник аккаунта: 3–16 символов, латиница, цифры и _"})
                    if len(password) < 10 or len(password) > 128: return self.reply(400, {"ok": False, "error": "Пароль должен содержать 10–128 символов"})
                    if not CODE_RE.fullmatch(license_code): return self.reply(400, {"ok": False, "error": "Введи корректный код активации из покупки"})
                    if c.execute("SELECT 1 FROM users WHERE username=?", (username,)).fetchone(): return self.reply(409, {"ok": False, "error": "Такой аккаунт уже существует"})
                    lhash = hashlib.sha256(license_code.encode()).hexdigest()
                    lic = c.execute("SELECT code_hash FROM licenses WHERE code_hash=? AND used_by IS NULL", (lhash,)).fetchone()
                    if not lic: return self.reply(403, {"ok": False, "error": "Код активации неверный или уже использован"})
                    salt, digest = hash_password(password)
                    uid = secrets.token_hex(16); fcode = new_friend_code(c); now = int(time.time())
                    c.execute("INSERT INTO users(id,username,salt,password_hash,friend_code,game_nick,created_at) VALUES(?,?,?,?,?,?,?)", (uid, username, salt, digest, fcode, username, now))
                    c.execute("UPDATE licenses SET used_by=?,used_at=? WHERE code_hash=?", (uid, now, lhash))
                    token = issue_session(c, uid)
                    row = c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
                    return self.reply(201, {"ok": True, "access_token": token, "expires_in": TOKEN_TTL, "user": self.public_user(row)})
                if path == "/v1/login":
                    username = str(data.get("username", "")).strip(); password = str(data.get("password", ""))
                    row = c.execute("SELECT * FROM users WHERE username=? AND active=1", (username,)).fetchone()
                    if not row or not verify_password(password, row["salt"], row["password_hash"]): return self.reply(401, {"ok": False, "error": "Неверный логин или пароль"})
                    token = issue_session(c, row["id"])
                    return self.reply(200, {"ok": True, "access_token": token, "expires_in": TOKEN_TTL, "user": self.public_user(row)})
                if path == "/v1/admin/licenses":
                    if not ADMIN_KEY or not hmac.compare_digest(self.headers.get("X-Admin-Key", ""), ADMIN_KEY): return self.reply(403, {"ok": False, "error": "Admin key rejected"})
                    codes = data.get("codes", [])
                    if not isinstance(codes, list) or not 1 <= len(codes) <= 500: return self.reply(400, {"ok": False, "error": "codes must contain 1..500 license strings"})
                    for code in codes: add_license(c, code)
                    return self.reply(201, {"ok": True, "created": len(codes)})
                user = self.auth_user(c)
                if not user: return self.reply(401, {"ok": False, "error": "Требуется вход в аккаунт Borsh"})
                if path == "/v1/game-token":
                    if user["token_scope"] != "account": return self.reply(403, {"ok": False, "error": "Требуется полная сессия лаунчера"})
                    game_token = issue_session(c, user["id"], scope="game", ttl=GAME_TOKEN_TTL)
                    return self.reply(200, {"ok": True, "access_token": game_token, "expires_in": GAME_TOKEN_TTL})
                if user["token_scope"] != "account" and path not in ("/v1/friends",) and not path.startswith("/v1/presence/"):
                    return self.reply(403, {"ok": False, "error": "Эта операция недоступна игровому токену"})
                if path == "/v1/logout":
                    # Revoke the account session and all short-lived game tokens for this user.
                    c.execute("DELETE FROM sessions WHERE user_id=?", (user["id"],))
                    return self.reply(200, {"ok": True})
                if path == "/v1/password":
                    current = str(data.get("current_password", "")); new = str(data.get("new_password", ""))
                    if not verify_password(current, user["salt"], user["password_hash"]): return self.reply(401, {"ok": False, "error": "Текущий пароль неверный"})
                    if len(new) < 10 or len(new) > 128: return self.reply(400, {"ok": False, "error": "Новый пароль должен содержать 10–128 символов"})
                    salt, digest = hash_password(new)
                    c.execute("UPDATE users SET salt=?,password_hash=? WHERE id=?", (salt,digest,user["id"]))
                    c.execute("DELETE FROM sessions WHERE user_id=?", (user["id"],))
                    token = issue_session(c, user["id"])
                    return self.reply(200, {"ok": True, "access_token": token})
                if path == "/v1/friends":
                    code = str(data.get("code", "")).strip().upper()
                    friend = c.execute("SELECT * FROM users WHERE friend_code=? AND active=1", (code,)).fetchone()
                    if not friend: return self.reply(404, {"ok": False, "error": "Код друга не найден"})
                    if friend["id"] == user["id"]: return self.reply(400, {"ok": False, "error": "Нельзя добавить самого себя"})
                    now = int(time.time())
                    c.execute("INSERT OR IGNORE INTO friendships(user_id,friend_id,created_at) VALUES(?,?,?)", (user["id"],friend["id"],now))
                    c.execute("INSERT OR IGNORE INTO friendships(user_id,friend_id,created_at) VALUES(?,?,?)", (friend["id"],user["id"],now))
                    return self.reply(200, {"ok": True, "friend": {"username": friend["username"], "game_nick": friend["game_nick"]}})
                if path == "/v1/me/profile":
                    nick = str(data.get("game_nick", "")).strip()
                    if not USER_RE.fullmatch(nick): return self.reply(400, {"ok": False, "error": "Игровой ник: 3–16 символов"})
                    c.execute("UPDATE users SET game_nick=? WHERE id=?", (nick,user["id"]))
                    return self.reply(200, {"ok": True, "game_nick": nick})
                if path.startswith("/v1/presence/"):
                    server_hash = path.split("/", 3)[-1]
                    if not re.fullmatch(r"[a-f0-9]{16,64}", server_hash): return self.reply(400, {"ok": False, "error": "Invalid server hash"})
                    player_uuid = str(data.get("player_uuid", ""))
                    payload = data.get("presence")
                    if not re.fullmatch(r"[0-9a-fA-F-]{32,36}", player_uuid) or not isinstance(payload, dict): return self.reply(400, {"ok": False, "error": "Invalid presence payload"})
                    safe = {}
                    allowed = {"mc","n","p","c","a","w","ae","we","hat","headHalo","halo","orbit","e","t","f","party","q","qt","gx","gy","gz","gf","gi","gt","gd","cape","pc","pr","md","mx","my","mz","mt","ph","pt"}
                    for k,v in payload.items():
                        if k in allowed and isinstance(v,(str,int,float,bool,list,dict)):
                            safe[k] = v
                    now = int(time.time())
                    previous = c.execute("SELECT payload FROM presence WHERE user_id=? AND server_hash=?", (user["id"], server_hash)).fetchone()
                    if previous:
                        try:
                            merged = json.loads(previous["payload"])
                            if isinstance(merged, dict): merged.update(safe)
                            else: merged = dict(safe)
                        except (TypeError, ValueError):
                            merged = dict(safe)
                    else:
                        merged = dict(safe)
                    if len(json_bytes(merged)) > 8192: return self.reply(413, {"ok": False, "error": "Presence too large"})
                    c.execute("INSERT INTO presence(user_id,server_hash,player_uuid,payload,updated_at) VALUES(?,?,?,?,?) ON CONFLICT(user_id,server_hash) DO UPDATE SET player_uuid=excluded.player_uuid,payload=excluded.payload,updated_at=excluded.updated_at",
                              (user["id"],server_hash,player_uuid,json.dumps(merged,separators=(",",":")),now))
                    return self.reply(200, {"ok": True, "timestamp": now})
            return self.reply(404, {"ok": False, "error": "Not found"})
        except sqlite3.IntegrityError:
            return self.reply(409, {"ok": False, "error": "Duplicate or invalid account data"})
        except Exception as e:
            return self.reply(400, {"ok": False, "error": str(e)[:180]})

    def do_DELETE(self):
        try:
            parsed = urlparse(self.path); path = parsed.path.rstrip("/")
            with db() as c:
                user = self.auth_user(c)
                if not user: return self.reply(401, {"ok": False, "error": "Требуется вход"})
                if user["token_scope"] != "account" and not (path.startswith("/v1/friends/") or path.startswith("/v1/presence/")):
                    return self.reply(403, {"ok": False, "error": "Эта операция недоступна игровому токену"})
                if path.startswith("/v1/friends/"):
                    username = unquote(path.rsplit("/",1)[-1])
                    target = c.execute("SELECT id FROM users WHERE username=? COLLATE NOCASE OR game_nick=? COLLATE NOCASE", (username, username)).fetchone()
                    if not target: return self.reply(404, {"ok": False, "error": "Друг не найден"})
                    c.execute("DELETE FROM friendships WHERE (user_id=? AND friend_id=?) OR (user_id=? AND friend_id=?)", (user["id"],target["id"],target["id"],user["id"]))
                    return self.reply(200, {"ok": True})
                if path.startswith("/v1/presence/"):
                    server_hash = path.split("/", 3)[-1]
                    query = parse_qs(parsed.query); player_uuid = (query.get("player_uuid") or [""])[0]
                    c.execute("DELETE FROM presence WHERE user_id=? AND server_hash=? AND player_uuid=?", (user["id"],server_hash,player_uuid))
                    return self.reply(200, {"ok": True})
            return self.reply(404, {"ok": False, "error": "Not found"})
        except Exception as e:
            return self.reply(400, {"ok": False, "error": str(e)[:180]})


def serve():
    init_db()
    print(f"Borsh API listening on {HOST}:{PORT}; database={DB_PATH}")
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()

if __name__ == "__main__":
    serve()
