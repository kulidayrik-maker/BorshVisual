const TOKEN_TTL = 30 * 24 * 60 * 60;
const GAME_TOKEN_TTL = 12 * 60 * 60;
const PBKDF2_ROUNDS = 100_000; // Cloudflare Workers WebCrypto limit
const USER_RE = /^[A-Za-z0-9_]{3,16}$/;
const CODE_RE = /^BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$/;
const HASH_RE = /^[a-f0-9]{16,64}$/;
const UUID_RE = /^[0-9a-fA-F-]{32,36}$/;
const ALLOWED_PRESENCE = new Set([
  "mc",
  "n","p","c","a","w","ae","we","hat","headHalo","halo","orbit","e","t","f","party","q","qt",
  "gx","gy","gz","gf","gi","gt","gd","cape","pc","pr","md","mx","my","mz","mt","ph","pt"
]);

// Seed password verifiers are PBKDF2-SHA256 hashes; plaintext passwords are never shipped.
const SEED_USERS = [
  { id: "seed-yarika-0001", username: "Yarika", salt: "TavMH481ZdayuXsKSzWZLA==", password_hash: "fpLHkxsjZYppAKV5mUK4wnRMRJYdyS4ukCT6kQi0rgs=", friend_code: "BV-YARI-KA00-0001" },
  { id: "seed-artyra-0002", username: "Artyra", salt: "BfqdyqP/hGwy3ad1Pd3+Ng==", password_hash: "r3OGvpTeul0KtNd+Sh9qXMIQ+o3eFUxw7hG+t6NZLdk=", friend_code: "BV-ARTY-RA00-0002" }
];

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Admin-Key",
      "Access-Control-Expose-Headers": "Content-Disposition",
      ...extraHeaders
    }
  });
}
function b64(bytes) {
  let s = "";
  for (const b of new Uint8Array(bytes)) s += String.fromCharCode(b);
  return btoa(s);
}
function unb64(value) {
  const s = atob(value);
  const out = new Uint8Array(s.length);
  for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
  return out;
}
function hex(bytes) {
  return [...new Uint8Array(bytes)].map(x => x.toString(16).padStart(2, "0")).join("");
}
async function sha256(value) {
  return hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
}
async function passwordHash(password, saltBytes = crypto.getRandomValues(new Uint8Array(16))) {
  const material = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: saltBytes, iterations: PBKDF2_ROUNDS }, material, 256);
  return { salt: b64(saltBytes), password_hash: b64(bits) };
}
async function verifyPassword(password, salt64, expected64) {
  try {
    const saltBytes = unb64(salt64);
    const expected = unb64(expected64);
    const material = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
    const bits = new Uint8Array(await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: saltBytes, iterations: PBKDF2_ROUNDS }, material, expected.length * 8));
    if (bits.length !== expected.length) return false;
    let diff = 0;
    for (let i = 0; i < bits.length; i++) diff |= bits[i] ^ expected[i];
    return diff === 0;
  } catch { return false; }
}
function randomId(bytes = 16) {
  return hex(crypto.getRandomValues(new Uint8Array(bytes)));
}
function randomToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(36));
  return btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function randomFriendCode() {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let raw = "";
  const bytes = crypto.getRandomValues(new Uint8Array(12));
  for (const b of bytes) raw += chars[b % chars.length];
  return `BV-${raw.slice(0,4)}-${raw.slice(4,8)}-${raw.slice(8,12)}`;
}
function nowSec() { return Math.floor(Date.now() / 1000); }
async function bodyJson(request) {
  const raw = await request.text();
  if (raw.length > 65536) throw new Error("Request body too large");
  const value = raw ? JSON.parse(raw) : {};
  if (!value || Array.isArray(value) || typeof value !== "object") throw new Error("JSON object required");
  return value;
}
function publicUser(row) {
  return { id: row.id, username: row.username, friend_code: row.friend_code, game_nick: row.game_nick || "" };
}
async function ensureSeeds(db) {
  for (const user of SEED_USERS) {
    await db.prepare(`INSERT OR IGNORE INTO users (id, username, salt, password_hash, friend_code, game_nick, created_at)
      VALUES (?, ?, ?, ?, ?, ?, ?)`)
      .bind(user.id, user.username, user.salt, user.password_hash, user.friend_code, user.username, nowSec()).run();
  }
}
async function authUser(request, db) {
  const header = request.headers.get("Authorization") || "";
  if (!header.startsWith("Bearer ")) return null;
  const token = header.slice(7).trim();
  if (token.length < 30) return null;
  const digest = await sha256(token);
  return await db.prepare(`SELECT u.*, s.scope AS token_scope FROM sessions s JOIN users u ON u.id=s.user_id
    WHERE s.token_hash=? AND s.expires_at>? AND u.active=1`).bind(digest, nowSec()).first();
}
async function issueSession(db, userId, scope = "account", ttl = TOKEN_TTL) {
  const token = randomToken();
  const now = nowSec();
  await db.prepare("INSERT INTO sessions (token_hash,user_id,expires_at,created_at,scope) VALUES (?,?,?,?,?)")
    .bind(await sha256(token), userId, now + ttl, now, scope).run();
  return token;
}
async function cleanup(db) {
  const now = nowSec();
  await db.batch([
    db.prepare("DELETE FROM sessions WHERE expires_at < ?").bind(now),
    db.prepare("DELETE FROM presence WHERE updated_at < ?").bind(now - 45)
  ]);
}
function responseError(message, status = 400) { return json({ ok: false, error: message }, status); }

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Admin-Key",
      "Access-Control-Expose-Headers": "Content-Disposition",
      "Access-Control-Max-Age": "86400"
    }});
    if (!env.DB) return responseError("D1 binding DB is not configured", 500);
    try {
      await ensureSeeds(env.DB);
      const url = new URL(request.url);
      const path = url.pathname.replace(/\/+$/, "") || "/";
      if (path === "/health" && request.method === "GET") return json({ ok: true, service: "BorshVisual Accounts", api: 1 });
      await cleanup(env.DB);

      if (request.method === "GET") {
        const user = await authUser(request, env.DB);
        if (path === "/v1/me") {
          if (!user || user.token_scope !== "account") return responseError("Сессия аккаунта истекла. Войди снова.", 401);
          const license = await env.DB.prepare("SELECT COUNT(*) AS total FROM licenses WHERE used_by=?").bind(user.id).first();
          const licenseCount = Number(license?.total || 0);
          return json({ ok: true, user: publicUser(user), license: { active: licenseCount > 0, count: licenseCount } });
        }
        if (path === "/v1/download") {
          if (!user || user.token_scope !== "account") return responseError("Войди в аккаунт BorshVisual", 401);
          const license = await env.DB.prepare("SELECT 1 AS yes FROM licenses WHERE used_by=? LIMIT 1").bind(user.id).first();
          if (!license) return responseError("Для скачивания нужна активная лицензия. Получи ключ на FunPay и активируй его в аккаунте.", 403);
          if (!env.LAUNCHERS) return responseError("Хранилище загрузок ещё не подключено. Попробуй позже.", 503);
          const objectKey = String(env.LAUNCHER_OBJECT_KEY || "BorshVisual-Windows-Complete.zip");
          const object = await env.LAUNCHERS.get(objectKey);
          if (!object) return responseError("Файл лаунчера пока не загружен. Попробуй позже.", 404);
          const headers = new Headers();
          object.writeHttpMetadata(headers);
          headers.set("Content-Type", "application/zip");
          headers.set("Content-Disposition", 'attachment; filename="BorshVisual-Windows-Complete.zip"');
          headers.set("Cache-Control", "private, no-store");
          headers.set("Access-Control-Allow-Origin", "*");
          headers.set("Access-Control-Expose-Headers", "Content-Disposition");
          if (object.size) headers.set("Content-Length", String(object.size));
          if (object.httpEtag) headers.set("ETag", object.httpEtag);
          return new Response(object.body, { status: 200, headers });
        }
        if (path === "/v1/friends") {
          if (!user) return responseError("Требуется вход", 401);
          const rows = await env.DB.prepare(`SELECT u.username,u.game_nick,u.friend_code FROM friendships f
            JOIN users u ON u.id=f.friend_id WHERE f.user_id=? ORDER BY u.username COLLATE NOCASE`).bind(user.id).all();
          return json({ ok: true, friends: rows.results || [], friend_code: user.friend_code });
        }
        if (path.startsWith("/v1/presence/")) {
          if (!user || !["account", "game"].includes(user.token_scope)) return responseError("Требуется активная сессия Borsh", 401);
          const serverHash = path.slice("/v1/presence/".length);
          if (!HASH_RE.test(serverHash)) return responseError("Invalid server hash");
          const rows = await env.DB.prepare(`SELECT p.user_id,p.player_uuid,p.payload,p.updated_at,u.username,u.game_nick
            FROM presence p JOIN users u ON u.id=p.user_id WHERE p.server_hash=? AND p.updated_at>?`)
            .bind(serverHash, nowSec() - 45).all();
          const players = {};
          for (const row of rows.results || []) {
            if (row.user_id === user.id) continue;
            try {
              const payload = JSON.parse(row.payload);
              payload.h = row.updated_at;
              payload.n = row.game_nick || row.username;
              players[row.player_uuid] = payload;
            } catch { /* skip malformed row */ }
          }
          return json({ ok: true, players });
        }
        return responseError("Not found", 404);
      }

      if (request.method === "POST") {
        const data = await bodyJson(request);
        if (path === "/v1/admin/licenses") {
          const adminKey = env.BORSH_ADMIN_KEY || "";
          const supplied = request.headers.get("X-Admin-Key") || "";
          if (!adminKey || supplied !== adminKey) return responseError("Admin key rejected", 403);
          const codes = data.codes;
          if (!Array.isArray(codes) || codes.length < 1 || codes.length > 500) return responseError("codes must contain 1..500 license strings");
          const seen = new Set();
          const statements = [];
          for (const raw of codes) {
            const code = String(raw).trim().toUpperCase();
            if (!CODE_RE.test(code) || seen.has(code)) return responseError("Invalid or duplicate license code");
            seen.add(code);
            // Idempotent issuance: retrying the same locally-saved pending batch is safe.
            statements.push(env.DB.prepare("INSERT OR IGNORE INTO licenses (code_hash, issued_at) VALUES (?,?)").bind(await sha256(code), nowSec()));
          }
          let results;
          try { results = await env.DB.batch(statements); }
          catch (error) { return responseError(`License batch failed: ${String(error?.message || error).slice(0,120)}`, 500); }
          const created = (results || []).reduce((sum, item) => sum + Number(item?.meta?.changes || 0), 0);
          return json({ ok: true, accepted: codes.length, created, already_exists: codes.length - created }, 201);
        }
        if (path === "/v1/register") {
          const username = String(data.username || "").trim();
          const password = String(data.password || "");
          const licenseCode = String(data.license_code || "").trim().toUpperCase();
          if (!USER_RE.test(username)) return responseError("Ник аккаунта: 3–16 символов, латиница, цифры и _");
          if (password.length < 10 || password.length > 128) return responseError("Пароль должен содержать 10–128 символов");
          if (!CODE_RE.test(licenseCode)) return responseError("Введи корректный код активации из покупки");
          const exists = await env.DB.prepare("SELECT 1 AS yes FROM users WHERE username=?").bind(username).first();
          if (exists) return responseError("Такой аккаунт уже существует", 409);
          const licenseHash = await sha256(licenseCode);
          const license = await env.DB.prepare("SELECT code_hash FROM licenses WHERE code_hash=? AND used_by IS NULL").bind(licenseHash).first();
          if (!license) return responseError("Код активации неверный или уже использован", 403);
          const hashed = await passwordHash(password);
          const uid = randomId();
          const friendCode = randomFriendCode();
          const now = nowSec();
          const claimed = await env.DB.prepare("UPDATE licenses SET used_by=?, used_at=? WHERE code_hash=? AND used_by IS NULL")
            .bind(uid, now, licenseHash).run();
          if ((claimed.meta?.changes || 0) !== 1) return responseError("Код активации уже использован", 403);
          try {
            await env.DB.prepare(`INSERT INTO users (id,username,salt,password_hash,friend_code,game_nick,created_at)
              VALUES (?,?,?,?,?,?,?)`).bind(uid, username, hashed.salt, hashed.password_hash, friendCode, username, now).run();
            const token = await issueSession(env.DB, uid);
            const row = await env.DB.prepare("SELECT * FROM users WHERE id=?").bind(uid).first();
            return json({ ok: true, access_token: token, expires_in: TOKEN_TTL, user: publicUser(row) }, 201);
          } catch (error) {
            await env.DB.prepare("UPDATE licenses SET used_by=NULL, used_at=NULL WHERE code_hash=? AND used_by=?").bind(licenseHash, uid).run();
            throw error;
          }
        }
        if (path === "/v1/login") {
          const username = String(data.username || "").trim();
          const password = String(data.password || "");
          const row = await env.DB.prepare("SELECT * FROM users WHERE username=? AND active=1").bind(username).first();
          if (!row || !(await verifyPassword(password, row.salt, row.password_hash))) return responseError("Неверный логин или пароль", 401);
          const token = await issueSession(env.DB, row.id);
          return json({ ok: true, access_token: token, expires_in: TOKEN_TTL, user: publicUser(row) });
        }
        const user = await authUser(request, env.DB);
        if (!user) return responseError("Требуется вход в аккаунт Borsh", 401);
        if (path === "/v1/activate") {
          if (user.token_scope !== "account") return responseError("Для активации войди в аккаунт сайта", 403);
          const code = String(data.license_code || data.code || "").trim().toUpperCase();
          if (!CODE_RE.test(code)) return responseError("Введи корректный код активации из FunPay");
          const licenseHash = await sha256(code);
          const claimed = await env.DB.prepare("UPDATE licenses SET used_by=?, used_at=? WHERE code_hash=? AND used_by IS NULL")
            .bind(user.id, nowSec(), licenseHash).run();
          if ((claimed.meta?.changes || 0) !== 1) return responseError("Код неверный или уже использован", 403);
          const license = await env.DB.prepare("SELECT COUNT(*) AS total FROM licenses WHERE used_by=?").bind(user.id).first();
          return json({ ok: true, license: { active: true, count: Number(license?.total || 1) } });
        }
        if (path === "/v1/game-token") {
          if (user.token_scope !== "account") return responseError("Требуется полная сессия лаунчера", 403);
          const gameToken = await issueSession(env.DB, user.id, "game", GAME_TOKEN_TTL);
          return json({ ok: true, access_token: gameToken, expires_in: GAME_TOKEN_TTL });
        }
        if (user.token_scope !== "account" && path !== "/v1/friends" && !path.startsWith("/v1/presence/")) return responseError("Эта операция недоступна игровому токену", 403);
        if (path === "/v1/logout") {
          await env.DB.prepare("DELETE FROM sessions WHERE user_id=?").bind(user.id).run();
          return json({ ok: true });
        }
        if (path === "/v1/password") {
          const current = String(data.current_password || "");
          const next = String(data.new_password || "");
          if (!(await verifyPassword(current, user.salt, user.password_hash))) return responseError("Текущий пароль неверный", 401);
          if (next.length < 10 || next.length > 128) return responseError("Новый пароль должен содержать 10–128 символов");
          const hashed = await passwordHash(next);
          await env.DB.prepare("UPDATE users SET salt=?, password_hash=? WHERE id=?").bind(hashed.salt, hashed.password_hash, user.id).run();
          await env.DB.prepare("DELETE FROM sessions WHERE user_id=?").bind(user.id).run();
          const token = await issueSession(env.DB, user.id);
          return json({ ok: true, access_token: token });
        }
        if (path === "/v1/friends") {
          const code = String(data.code || "").trim().toUpperCase();
          const nick = String(data.nick || "").trim();
          if (!code && nick) {                       // добавление по нику: односторонне, друг сам решает, добавлять ли в ответ
            const target = await env.DB.prepare("SELECT * FROM users WHERE active=1 AND (game_nick=? COLLATE NOCASE OR username=? COLLATE NOCASE) LIMIT 1").bind(nick, nick).first();
            if (!target) return responseError("Игрок с таким ником не найден среди пользователей Borsh", 404);
            if (target.id === user.id) return responseError("Нельзя добавить самого себя");
            await env.DB.prepare("INSERT OR IGNORE INTO friendships (user_id,friend_id,created_at) VALUES (?,?,?)").bind(user.id, target.id, nowSec()).run();
            return json({ ok: true, friend: { username: target.username, game_nick: target.game_nick } });
          }
          const friend = await env.DB.prepare("SELECT * FROM users WHERE friend_code=? AND active=1").bind(code).first();
          if (!friend) return responseError("Код друга не найден", 404);
          if (friend.id === user.id) return responseError("Нельзя добавить самого себя");
          const now = nowSec();
          await env.DB.batch([
            env.DB.prepare("INSERT OR IGNORE INTO friendships (user_id,friend_id,created_at) VALUES (?,?,?)").bind(user.id, friend.id, now),
            env.DB.prepare("INSERT OR IGNORE INTO friendships (user_id,friend_id,created_at) VALUES (?,?,?)").bind(friend.id, user.id, now)
          ]);
          return json({ ok: true, friend: { username: friend.username, game_nick: friend.game_nick } });
        }
        if (path === "/v1/me/profile") {
          const nick = String(data.game_nick || "").trim();
          if (!USER_RE.test(nick)) return responseError("Игровой ник: 3–16 символов");
          await env.DB.prepare("UPDATE users SET game_nick=? WHERE id=?").bind(nick, user.id).run();
          return json({ ok: true, game_nick: nick });
        }
        if (path.startsWith("/v1/presence/")) {
          const serverHash = path.slice("/v1/presence/".length);
          if (!HASH_RE.test(serverHash)) return responseError("Invalid server hash");
          const playerUuid = String(data.player_uuid || "");
          const payload = data.presence;
          if (!UUID_RE.test(playerUuid) || !payload || typeof payload !== "object" || Array.isArray(payload)) return responseError("Invalid presence payload");
          const safe = {};
          for (const [key, value] of Object.entries(payload)) {
            if (ALLOWED_PRESENCE.has(key) && ["string", "number", "boolean", "object"].includes(typeof value)) safe[key] = value;
          }
          const previous = await env.DB.prepare("SELECT payload FROM presence WHERE user_id=? AND server_hash=?").bind(user.id, serverHash).first();
          let merged = {};
          if (previous) { try { merged = JSON.parse(previous.payload) || {}; } catch { merged = {}; } }
          Object.assign(merged, safe);
          if (new TextEncoder().encode(JSON.stringify(merged)).length > 8192) return responseError("Presence too large", 413);
          const now = nowSec();
          await env.DB.prepare(`INSERT INTO presence (user_id,server_hash,player_uuid,payload,updated_at) VALUES (?,?,?,?,?)
            ON CONFLICT(user_id,server_hash) DO UPDATE SET player_uuid=excluded.player_uuid,payload=excluded.payload,updated_at=excluded.updated_at`)
            .bind(user.id, serverHash, playerUuid, JSON.stringify(merged), now).run();
          return json({ ok: true, timestamp: now });
        }
        return responseError("Not found", 404);
      }

      if (request.method === "DELETE") {
        const user = await authUser(request, env.DB);
        if (!user) return responseError("Требуется вход", 401);
        const url = new URL(request.url);
        const path = url.pathname.replace(/\/+$/, "") || "/";
        if (user.token_scope !== "account" && !(path.startsWith("/v1/friends/") || path.startsWith("/v1/presence/"))) return responseError("Эта операция недоступна игровому токену", 403);
        if (path.startsWith("/v1/friends/")) {
          const nick = decodeURIComponent(path.slice("/v1/friends/".length));
          const target = await env.DB.prepare("SELECT id FROM users WHERE username=? COLLATE NOCASE OR game_nick=? COLLATE NOCASE").bind(nick, nick).first();
          if (!target) return responseError("Друг не найден", 404);
          await env.DB.prepare("DELETE FROM friendships WHERE (user_id=? AND friend_id=?) OR (user_id=? AND friend_id=?)")
            .bind(user.id, target.id, target.id, user.id).run();
          return json({ ok: true });
        }
        if (path.startsWith("/v1/presence/")) {
          const serverHash = path.slice("/v1/presence/".length);
          const playerUuid = url.searchParams.get("player_uuid") || "";
          await env.DB.prepare("DELETE FROM presence WHERE user_id=? AND server_hash=? AND player_uuid=?")
            .bind(user.id, serverHash, playerUuid).run();
          return json({ ok: true });
        }
        return responseError("Not found", 404);
      }
      return responseError("Method not allowed", 405);
    } catch (error) {
      return responseError(String(error?.message || "Internal error").slice(0, 180), 400);
    }
  }
};
