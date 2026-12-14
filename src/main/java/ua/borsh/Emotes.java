package ua.borsh;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * Синхронизация между игроками с Borsh Visual: присутствие, питомцы, косметика и анимации.
 * Чужие питомцы, косметика и анимации видны только друзьям (см. {@link Friends}), у которых тоже стоит Borsh Visual.
 */
public class Emotes {
    // Общий relay нужен обоим игрокам: сервер Minecraft сам по себе не пересылает клиентские косметики.
    // URL и Firebase Web API key задаются в окне «Друзья» и хранятся в config/borshvisual-sync.properties.
    private static final Path SYNC_FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-sync.properties");
    private static volatile String URL = "", API_KEY = "";
    private static volatile String idToken = "", refreshToken = "", syncStatus = "Синхронизация не настроена";
    private static volatile long tokenExpiresAt;
    private static boolean authBusy;
    public static final String[] NAMES = {"Махать", "Шаффл", "Диско", "Ура!", "Робот", "Флосс"};
    private static final long ALIVE_MS = 35_000, BEAT_MS = 10_000, POLL_MS = 1_000, MAX_MS = 20_000, FADE_MS = 250;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    public record RemoteStyle(int aura, int wings, boolean auraEnabled, boolean wingsEnabled,
                              boolean hat, boolean headHalo, boolean halo, boolean orbit) {}
    private static final Map<UUID, RemoteStyle> styles = new HashMap<>();
    // Friend list published by each online client. A one-way local add is enough:
    // if A adds B, B can see A's cosmetics without having to add A back.
    private static final Map<UUID, Set<String>> sharedFriendLists = new HashMap<>();
    private record PendingAnim(UUID playerId, int type) {}
    private static int lastAnimType = -1;
    private static long lastAnimStamp = System.currentTimeMillis();
    static { loadSyncConfig(); }

    /** Одна играющая анимация. */
    public static final class Anim {
        final int type;
        final long start = System.currentTimeMillis();
        long stop;
        int ticks;
        Anim(int type) { this.type = type; }
        public int type() { return type; }
        public float time() { return (System.currentTimeMillis() - start) / 1000f; }
        /** 0..1: плавно входит в позу и выходит из неё. */
        public float weight() {
            long now = System.currentTimeMillis();
            float in = Math.min(1f, (now - start) / (float) FADE_MS);
            float out = stop == 0 ? 1f : Math.max(0f, 1f - (now - stop) / (float) FADE_MS);
            float k = in * out;
            return k * k * (3f - 2f * k);
        }
    }

    private static final Map<UUID, Anim> active = new HashMap<>();      // я и друзья, которые сейчас танцуют
    private static final Map<UUID, String> users = new HashMap<>();     // кто сейчас в сети с Borsh Visual на этом сервере
    private static final Map<UUID, Integer> pets = new HashMap<>();     // их питомцы
    private static final Map<UUID, Integer> cosmetics = new HashMap<>(); // их косметические эффекты
    private static final Map<UUID, Long> lastBeat = new HashMap<>(), lastChange = new HashMap<>(), seenT = new HashMap<>();
    private static String room = "";
    private static UUID self;
    private static boolean first = true, busy;
    private static long nextBeat, nextPoll;

    private static synchronized void loadSyncConfig() {
        try {
            if (!Files.exists(SYNC_FILE)) return;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(SYNC_FILE)) { p.load(r); }
            URL = normalizeUrl(p.getProperty("firebaseUrl", ""));
            API_KEY = p.getProperty("firebaseApiKey", "").trim();
            syncStatus = configured() ? "Ожидание авторизации Firebase" : "Синхронизация не настроена";
        } catch (Exception e) { syncStatus = "Не удалось прочитать настройки синхронизации"; }
    }

    private static String normalizeUrl(String value) {
        String v = value == null ? "" : value.trim();
        while (v.endsWith("/")) v = v.substring(0, v.length() - 1);
        return v;
    }

    private static boolean validFirebaseUrl(String value) {
        try {
            URI u = URI.create(normalizeUrl(value));
            String host = u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && host != null &&
                (host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app")) &&
                u.getUserInfo() == null && u.getQuery() == null && u.getFragment() == null;
        } catch (Exception e) { return false; }
    }

    public static boolean configureSync(String url, String apiKey) {
        String cleanUrl = normalizeUrl(url), cleanKey = apiKey == null ? "" : apiKey.trim();
        if (!validFirebaseUrl(cleanUrl)) { syncStatus = "Нужен HTTPS URL Firebase Realtime Database"; return false; }
        if (!cleanKey.matches("[A-Za-z0-9_-]{20,200}")) { syncStatus = "Нужен корректный Firebase Web API key"; return false; }
        try {
            Files.createDirectories(SYNC_FILE.getParent());
            Properties p = new Properties(); p.setProperty("firebaseUrl", cleanUrl); p.setProperty("firebaseApiKey", cleanKey);
            Path tmp = SYNC_FILE.resolveSibling(SYNC_FILE.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, "BorshVisual friend sync; API key is a public app identifier"); }
            Files.move(tmp, SYNC_FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            URL = cleanUrl; API_KEY = cleanKey; idToken = ""; refreshToken = ""; tokenExpiresAt = 0;
            authBusy = false; syncStatus = "Подключение к Firebase…"; forget();
            return true;
        } catch (Exception e) { syncStatus = "Не удалось сохранить настройки синхронизации"; return false; }
    }

    public static String syncUrl() { return URL; }
    public static String syncApiKey() { return API_KEY; }
    public static String syncStatus() { return syncStatus; }
    public static boolean configured() { return !URL.isEmpty() && !API_KEY.isEmpty(); }

    /** Called whenever the local list changes so the updated list is published on the next client tick. */
    public static void friendsChanged() { nextBeat = 0; }

    private static String normalizeNick(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isFriend(UUID id, String name) {
        if (Friends.has(name)) return true;
        var mc = MinecraftClient.getInstance();
        if (id == null || mc.player == null || name == null) return false;
        String myName = normalizeNick(mc.player.getName().getString());
        return !myName.isEmpty() && sharedFriendLists.getOrDefault(id, Set.of()).contains(myName);
    }

    private static String base(MinecraftClient mc) {
        var server = mc.getCurrentServerEntry();
        if (!configured() || server == null) return null;
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(server.address.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return URL + "/emotes/" + java.util.HexFormat.of().formatHex(digest, 0, 12);
        } catch (Exception e) { return null; }
    }

    private static synchronized void ensureAuth() {
        if (!configured() || authBusy || !idToken.isEmpty() && System.currentTimeMillis() < tokenExpiresAt - 60_000) return;
        authBusy = true;
        boolean refresh = !refreshToken.isEmpty();
        String endpoint = refresh
            ? "https://securetoken.googleapis.com/v1/token?key=" + java.net.URLEncoder.encode(API_KEY, java.nio.charset.StandardCharsets.UTF_8)
            : "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + java.net.URLEncoder.encode(API_KEY, java.nio.charset.StandardCharsets.UTF_8);
        String body = refresh
            ? "grant_type=refresh_token&refresh_token=" + java.net.URLEncoder.encode(refreshToken, java.nio.charset.StandardCharsets.UTF_8)
            : "{\"returnSecureToken\":true}";
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(12))
            .header("Content-Type", refresh ? "application/x-www-form-urlencoded" : "application/json");
        HttpRequest req = b.POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
            synchronized (Emotes.class) {
                authBusy = false;
                if (err != null || res == null || res.statusCode() < 200 || res.statusCode() >= 300) {
                    String detail = "";
                    try {
                        JsonObject error = JsonParser.parseString(res == null ? "{}" : res.body()).getAsJsonObject();
                        JsonObject inner = error.has("error") && error.get("error").isJsonObject()
                            ? error.getAsJsonObject("error") : error;
                        detail = inner.has("message") ? inner.get("message").getAsString() : "";
                    } catch (Exception ignored) {}
                    if (detail.contains("OPERATION_NOT_ALLOWED")) syncStatus = "В Firebase включи Anonymous Authentication";
                    else if (detail.contains("API_KEY_INVALID")) syncStatus = "Неверный Firebase Web API key";
                    else if (detail.contains("PROJECT_NOT_FOUND")) syncStatus = "Firebase project не найден";
                    else syncStatus = "Firebase Auth error" + (detail.isEmpty() ? "" : ": " + detail);
                    if (refresh) { refreshToken = ""; idToken = ""; tokenExpiresAt = 0; }
                    return;
                }
                try {
                    JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                    idToken = o.has("idToken") ? o.get("idToken").getAsString() : o.get("id_token").getAsString();
                    refreshToken = o.has("refreshToken") ? o.get("refreshToken").getAsString() : o.get("refresh_token").getAsString();
                    long expires = o.has("expiresIn") ? Long.parseLong(o.get("expiresIn").getAsString())
                        : Long.parseLong(o.get("expires_in").getAsString());
                    tokenExpiresAt = System.currentTimeMillis() + Math.max(300, expires) * 1000L;
                    syncStatus = "Синхронизация подключена";
                } catch (Exception e) { idToken = ""; syncStatus = "Некорректный ответ Firebase Auth"; }
            }
        });
    }

    private static URI authorizedUri(String path) {
        return URI.create(path + (path.contains("?") ? "&" : "?") + "auth=" +
            java.net.URLEncoder.encode(idToken, java.nio.charset.StandardCharsets.UTF_8));
    }

    public static boolean remoteVisible(PlayerEntity p) { return visible(p); }
    public static RemoteStyle remoteStyle(PlayerEntity p) {
        return p == null || !visible(p) ? null : styles.get(p.getUuid());
    }

    // ── команды игрока ──

    public static void play(int type) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || type < 0 || type >= NAMES.length) return;
        active.put(mc.player.getUuid(), new Anim(type));
        lastAnimType = type; lastAnimStamp = System.currentTimeMillis();
        send(mc, "{\"e\":" + type + ",\"t\":" + lastAnimStamp + "}");
    }

    public static void stop(MinecraftClient mc) {
        var a = active.get(mc.player.getUuid());
        if (a == null || a.stop != 0) return;
        a.stop = System.currentTimeMillis();
        lastAnimType = -1; lastAnimStamp = a.stop;
        send(mc, "{\"e\":-1,\"t\":" + a.stop + "}");
    }

    /** Вызывается при выходе с сервера: убирает мою запись, чтобы друзья не видели меня «в сети». */
    public static void leave() {
        if (!room.isEmpty() && self != null && !idToken.isEmpty()) {
            HTTP.sendAsync(HttpRequest.newBuilder(authorizedUri(room + "/" + self + ".json"))
                .timeout(Duration.ofSeconds(5)).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        }
        forget();
        active.clear();
    }

    private static void send(MinecraftClient mc, String body) {
        String b = base(mc);
        if (b == null || idToken.isEmpty()) return;
        HTTP.sendAsync(HttpRequest.newBuilder(authorizedUri(b + "/" + mc.player.getUuid() + ".json"))
            .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.discarding());
    }

    private static void heartbeat(MinecraftClient mc) {
        JsonObject o = new JsonObject(), sv = new JsonObject();
        sv.addProperty(".sv", "timestamp");
        o.addProperty("n", mc.player.getName().getString());
        o.addProperty("p", Borsh.pet);
        o.addProperty("c", Borsh.cosmetic);
        o.addProperty("a", Cosmetics.aura);
        o.addProperty("w", Cosmetics.wings);
        o.addProperty("ae", Cosmetics.auraEnabled);
        o.addProperty("we", Cosmetics.wingsEnabled);
        o.addProperty("hat", Config.ON[8]);
        o.addProperty("headHalo", Config.ON[58]);
        o.addProperty("halo", Config.ON[70]);
        o.addProperty("orbit", Config.ON[71]);
        // Publish the local friend list alongside presence. This makes visibility one-way:
        // when I add a player, that player can see my cosmetics even before adding me back.
        JsonArray friendNames = new JsonArray();
        for (String friend : Friends.names()) friendNames.add(normalizeNick(friend));
        o.add("f", friendNames);
        o.addProperty("e", lastAnimType);
        o.addProperty("t", lastAnimStamp);
        o.add("h", sv);
        send(mc, o.toString());
    }

    // ── кто виден ──

    /** Можно ли мне видеть питомца и анимации этого игрока: это я сам или друг с Borsh Visual в сети. */
    private static boolean visible(PlayerEntity p) {
        var me = MinecraftClient.getInstance().player;
        if (me != null && p.getUuid().equals(me.getUuid())) return true;
        return users.containsKey(p.getUuid()) && isFriend(p.getUuid(), p.getName().getString());
    }

    /** Анимация, которую надо показать на этом игроке прямо сейчас (или null). Зовётся из рендера. */
    public static Anim animOf(PlayerEntity p) {
        Anim a = active.get(p.getUuid());
        return a != null && visible(p) ? a : null;
    }

    private static String realName(MinecraftClient mc, UUID id) {
        var h = mc.getNetworkHandler();
        var entry = h == null ? null : h.getPlayerListEntry(id);
        return entry == null ? null : entry.getProfile().getName();
    }

    /** Ники игроков с Borsh Visual на этом сервере, которых ещё нет в друзьях. */
    public static List<String> nearby() {
        var mc = MinecraftClient.getInstance();
        List<String> out = new ArrayList<>();
        for (UUID id : users.keySet()) {
            String n = realName(mc, id);
            if (n != null && !isFriend(id, n) && !(mc.player != null && id.equals(mc.player.getUuid()))) out.add(n);
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Друг сейчас на этом сервере и играет с Borsh Visual. */
    public static boolean online(String friend) {
        var mc = MinecraftClient.getInstance();
        for (UUID id : users.keySet()) if (friend.equalsIgnoreCase(realName(mc, id))) return true;
        return false;
    }

    // ── тик ──

    private static void forget() {
        room = "";
        first = true;
        busy = false;
        nextBeat = nextPoll = 0;
        users.clear(); pets.clear(); cosmetics.clear(); lastBeat.clear(); lastChange.clear(); seenT.clear();
        sharedFriendLists.clear();
        active.keySet().removeIf(id -> !id.equals(self));
        styles.clear();
    }

    public static void tick(MinecraftClient mc) {
        self = mc.player.getUuid();
        ensureAuth();
        long now = System.currentTimeMillis();
        String base = base(mc);
        if (base == null) {
            if (!room.isEmpty()) forget();
        } else {
            if (!base.equals(room)) { forget(); room = base; }
            if (!idToken.isEmpty()) {
                if (now >= nextBeat) { nextBeat = now + BEAT_MS; heartbeat(mc); }
                if (!busy && now >= nextPoll) { nextPoll = now + POLL_MS; poll(mc, base); }
            }
        }

        var mine = active.get(self);
        var p = mc.player;
        if (mine != null && mine.stop == 0 && (now - mine.start > MAX_MS || now - mine.start > 400
                && (p.getX() != p.prevX || p.getZ() != p.prevZ || !p.isOnGround() || p.isSneaking())))
            stop(mc);

        for (var it = active.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Anim a = e.getValue();
            var pl = mc.world.getPlayerByUuid(e.getKey());
            boolean mineAnim = e.getKey().equals(self);
            if (a.stop != 0 && now - a.stop > FADE_MS || !mineAnim && (now - a.start > MAX_MS + 2000
                    || pl != null && !visible(pl))) { it.remove(); continue; }
            if (pl == null || a.stop != 0) continue;
            a.ticks++;
            accent(mc, pl, a);
        }

        for (var pl : mc.world.getPlayers()) {
            boolean me = pl.getUuid().equals(self);
            if (pl.isSpectator() || !me && !visible(pl)) continue;
            int pet = me ? Borsh.pet : pets.getOrDefault(pl.getUuid(), 0);
            if (pet > 0 && pl.age % 4 == 0) {
                double k = now / 500.0 + (pl.getUuid().hashCode() & 7);
                mc.world.addParticle(petParticle(pet),
                    pl.getX() + Math.cos(k) * 0.9, pl.getY() + 1.7 + Math.sin(k * 2) * 0.15, pl.getZ() + Math.sin(k) * 0.9, 0, 0, 0);
            }
            int cosmetic = me ? Borsh.cosmetic : cosmetics.getOrDefault(pl.getUuid(), 0);
            if (cosmetic > 0) cosmeticEffect(mc, pl, cosmetic, now);
            if (!me) {
                RemoteStyle style = styles.get(pl.getUuid());
                if (style != null && style.auraEnabled() && pl.age % 4 == 0) {
                    int[] auraColors = {0xB388FF, 0x292333, 0x55C8FF, 0x8B5CFF};
                    int col = auraColors[Math.floorMod(style.aura(), auraColors.length)];
                    double angle = now * .002 + (pl.getUuid().hashCode() & 7);
                    mc.world.addParticle(new DustParticleEffect(col, .75f), pl.getX()+Math.cos(angle)*.72,
                        pl.getY()+.25+(pl.age%18)/12.0, pl.getZ()+Math.sin(angle)*.72, 0, .012, 0);
                }
            }
        }
    }

    private static void poll(MinecraftClient mc, String base) {
        if (idToken.isEmpty()) return;
        busy = true;
        HTTP.sendAsync(HttpRequest.newBuilder(authorizedUri(base + ".json")).timeout(Duration.ofSeconds(5)).build(),
            HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
                busy = false;
                if (err != null || res == null) { syncStatus = "Нет соединения с Firebase"; return; }
                if (res.statusCode() == 200 && base.equals(room)) { syncStatus = "Синхронизация подключена"; read(mc, res.body()); }
                else if (res.statusCode() == 401 || res.statusCode() == 403) syncStatus = "Firebase DB: проверь правила доступа";
                else syncStatus = "Firebase DB error: " + res.statusCode();
            }));
    }

    private static void read(MinecraftClient mc, String body) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        Map<UUID, String> aliveUsers = new HashMap<>();
        Map<UUID, Integer> alivePets = new HashMap<>();
        Map<UUID, Integer> aliveCosmetics = new HashMap<>();
        Map<UUID, RemoteStyle> aliveStyles = new HashMap<>();
        Map<UUID, Set<String>> aliveFriendLists = new HashMap<>();
        List<PendingAnim> pendingAnimations = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseString(body);
            if (root.isJsonObject()) for (var en : root.getAsJsonObject().entrySet()) {
                if (!en.getValue().isJsonObject()) continue;
                UUID id;
                try { id = UUID.fromString(en.getKey()); } catch (IllegalArgumentException ex) { continue; }
                JsonObject o = en.getValue().getAsJsonObject();
                if (!o.has("h")) continue;
                // Presence expires only after the server timestamp heartbeat stops changing.
                long h = o.get("h").getAsLong();
                Long old = lastBeat.put(id, h);
                if (old == null || old.longValue() != h) lastChange.put(id, now);
                boolean alive = now - lastChange.getOrDefault(id, 0L) <= ALIVE_MS;

                Long previousAnimationStamp = null;
                long animationStamp = 0;
                if (o.has("t") && o.has("e")) {
                    animationStamp = o.get("t").getAsLong();
                    previousAnimationStamp = seenT.put(id, animationStamp);
                }
                if (!alive || id.equals(self)) continue;
                aliveUsers.put(id, o.has("n") ? o.get("n").getAsString() : "");
                alivePets.put(id, o.has("p") ? o.get("p").getAsInt() : 0);
                aliveCosmetics.put(id, o.has("c") ? Math.max(0, Math.min(5, o.get("c").getAsInt())) : 0);
                Set<String> remoteFriendNames = new HashSet<>();
                if (o.has("f") && o.get("f").isJsonArray()) {
                    for (JsonElement friend : o.getAsJsonArray("f")) {
                        if (friend.isJsonPrimitive() && friend.getAsJsonPrimitive().isString()) {
                            String normalized = normalizeNick(friend.getAsString());
                            if (Friends.NICK.matcher(normalized).matches()) remoteFriendNames.add(normalized);
                        }
                    }
                }
                aliveFriendLists.put(id, remoteFriendNames);
                aliveStyles.put(id, new RemoteStyle(
                    o.has("a") ? Math.floorMod(o.get("a").getAsInt(), Cosmetics.AURAS.length) : 0,
                    o.has("w") ? Math.floorMod(o.get("w").getAsInt(), Cosmetics.WINGS.length) : 0,
                    o.has("ae") && o.get("ae").getAsBoolean(),
                    o.has("we") && o.get("we").getAsBoolean(),
                    o.has("hat") && o.get("hat").getAsBoolean(),
                    o.has("headHalo") && o.get("headHalo").getAsBoolean(),
                    o.has("halo") && o.get("halo").getAsBoolean(),
                    o.has("orbit") && o.get("orbit").getAsBoolean()));

                if (!first && o.has("e") && (previousAnimationStamp == null || previousAnimationStamp.longValue() != animationStamp))
                    pendingAnimations.add(new PendingAnim(id, o.get("e").getAsInt()));
            }

            // Install the received friend lists before deciding which remote animation/cosmetics are visible.
            sharedFriendLists.clear();
            sharedFriendLists.putAll(aliveFriendLists);

            if (!first) {
                for (var entry : aliveUsers.entrySet()) {
                    if (isFriend(entry.getKey(), entry.getValue()) && !users.containsKey(entry.getKey()))
                        Hud.notify("Друг в сети", entry.getValue() + " подключился к Borsh Visual");
                }
                for (var entry : users.entrySet()) {
                    if (isFriend(entry.getKey(), entry.getValue()) && !aliveUsers.containsKey(entry.getKey()))
                        Hud.notify("Друг вышел", entry.getValue() + " больше не в сети");
                }
            }

            first = false;
            users.clear(); users.putAll(aliveUsers);
            pets.clear(); pets.putAll(alivePets);
            cosmetics.clear(); cosmetics.putAll(aliveCosmetics);
            styles.clear(); styles.putAll(aliveStyles);

            for (PendingAnim event : pendingAnimations) {
                var pl = mc.world.getPlayerByUuid(event.playerId());
                if (pl == null || !visible(pl)) continue;
                if (event.type() >= 0 && event.type() < NAMES.length) {
                    active.put(event.playerId(), new Anim(event.type()));
                    Hud.notify("Друг начал анимацию", pl.getName().getString() + " — " + NAMES[event.type()]);
                } else {
                    var animation = active.get(event.playerId());
                    if (animation != null && animation.stop == 0) animation.stop = now;
                }
            }
            active.keySet().removeIf(id -> !id.equals(self) && !users.containsKey(id));
        } catch (RuntimeException ex) {
            syncStatus = "Ошибка данных друзей Firebase";
            ex.printStackTrace();
        }
    }

    // ── украшения вокруг танца ──

    private static void accent(MinecraftClient mc, PlayerEntity p, Anim a) {
        double x = p.getX(), y = p.getY(), z = p.getZ(), k = a.ticks * 0.3;
        var w = mc.world;
        switch (a.type) {
            case 0 -> { if (a.ticks % 6 == 0) w.addParticle(ParticleTypes.HEART, x + Math.cos(k) * 0.7, y + 2.1, z + Math.sin(k) * 0.7, 0, 0, 0); }
            case 1 -> { for (int i = 0; i < 3; i++) {
                double r = k + i * 2.094;
                dust(mc, x + Math.cos(r), y + (a.ticks % 30) / 14.0, z + Math.sin(r), i == 2 ? 0x5FBF4A : 0xC2185B);
            } }
            case 2 -> { if (a.ticks % 4 == 0) w.addParticle(ParticleTypes.NOTE, x + Math.cos(k), y + 2.1, z + Math.sin(k), (a.ticks % 24) / 24.0, 0, 0); }
            case 3 -> { if (a.ticks % 3 == 0) w.addParticle(ParticleTypes.HAPPY_VILLAGER, x + (Math.random() - 0.5), y + 2.2, z + (Math.random() - 0.5), 0, 0, 0); }
            case 4 -> { if (a.ticks % 4 == 0) w.addParticle(ParticleTypes.ELECTRIC_SPARK, x + (Math.random() - 0.5), y + 1.0 + Math.random(), z + (Math.random() - 0.5), 0, 0, 0); }
            case 5 -> { if (a.ticks % 2 == 0) dust(mc, x + Math.cos(k) * 0.8, y + 0.1, z + Math.sin(k) * 0.8, Config.color()); }
            default -> { }
        }
    }

    private static void dust(MinecraftClient mc, double x, double y, double z, int color) {
        mc.world.addParticle(new DustParticleEffect(color, 0.8f), x, y, z, 0, 0, 0);
    }

    /** Косметика вокруг персонажа: эффекты видны друзьям, у которых тоже установлен Borsh Visual. */
    private static void cosmeticEffect(MinecraftClient mc, PlayerEntity p, int type, long now) {
        double x = p.getX(), y = p.getY(), z = p.getZ();
        double phase = now / 240.0 + (p.getUuid().hashCode() & 15);
        switch (type) {
            case 1 -> { // Halo — вращающееся кольцо над головой
                if (p.age % 2 != 0) return;
                double a = phase;
                mc.world.addParticle(ParticleTypes.END_ROD, x + Math.cos(a) * 0.42, y + 2.35, z + Math.sin(a) * 0.42, 0, 0, 0);
            }
            case 2 -> { // Wings — две симметричные дуги за плечами
                if (p.age % 2 != 0) return;
                double yaw = Math.toRadians(p.getYaw());
                double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
                double sideX = Math.cos(yaw), sideZ = Math.sin(yaw);
                for (int side : new int[]{-1, 1}) for (int i = 0; i < 3; i++) {
                    double spread = 0.28 + i * 0.16;
                    double lift = 1.15 + i * 0.16 + Math.sin(phase + i) * 0.035;
                    mc.world.addParticle(ParticleTypes.END_ROD,
                        x + backX * 0.28 + sideX * spread * side,
                        y + lift,
                        z + backZ * 0.28 + sideZ * spread * side, 0, 0, 0);
                }
            }
            case 3 -> { // Aura — мягкое огненное кольцо вокруг тела
                if (p.age % 2 != 0) return;
                double a = phase * 0.75;
                mc.world.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    x + Math.cos(a) * 0.58, y + 0.25 + Math.floorMod(p.age, 20) / 18.0,
                    z + Math.sin(a) * 0.58, 0, 0.015, 0);
            }
            case 4 -> { // Hearts — сердца над персонажем
                if (p.age % 10 == 0) mc.world.addParticle(ParticleTypes.HEART,
                    x + Math.sin(phase) * 0.35, y + 2.1, z + Math.cos(phase) * 0.35, 0, 0.025, 0);
            }
            case 5 -> { // Sparks — электрические искры у плеч и ботинок
                if (p.age % 3 == 0) {
                    double a = phase * 1.4;
                    mc.world.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        x + Math.cos(a) * 0.36, y + (p.age % 2 == 0 ? 1.45 : 0.18), z + Math.sin(a) * 0.36, 0, 0, 0);
                }
            }
            default -> { }
        }
    }

    private static ParticleEffect petParticle(int pet) {
        return switch (pet) {
            case 1 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 2 -> ParticleTypes.HEART;
            case 4 -> ParticleTypes.SNOWFLAKE;
            case 5 -> ParticleTypes.END_ROD;
            case 6 -> ParticleTypes.CHERRY_LEAVES;
            case 7 -> new DustParticleEffect(0xC2185B, 1f);
            default -> ParticleTypes.NOTE;
        };
    }
}
