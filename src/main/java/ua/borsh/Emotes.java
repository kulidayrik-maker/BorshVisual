package ua.borsh;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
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
    private static final Path ACCOUNT_SYNC_FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-account.json");
    private static volatile String ACCOUNT_API_URL = "", ACCOUNT_TOKEN = "", ACCOUNT_NAME = "", ACCOUNT_FRIEND_CODE = "";
    private static volatile String URL = "", API_KEY = "";
    private static volatile String idToken = "", refreshToken = "", syncStatus = "Синхронизация не настроена";
    private static volatile long tokenExpiresAt;
    private static boolean authBusy;
    public static final String[] NAMES = {"Махать", "Шаффл", "Диско", "Ура!", "Робот", "Флосс", "Сердце", "Поклон", "Рок", "Салют"};
    private static final String[] QUICK_PHRASES = {"Привет!", "GG!", "Пойдём!", "Помоги!", "Спасибо!", "Отличная игра!", "Я здесь.", "Подожди меня.", "Нужна помощь!", "Классный момент!"};
    public record GraffitiStamp(String dimension, int x, int y, int z, int face, int style, long stamp, UUID owner) {}
    private static volatile GraffitiStamp localGraffiti;
    private static final Map<UUID, GraffitiStamp> remoteGraffiti = new HashMap<>();
    private static String lastPhrase = "";
    private static long lastPhraseStamp = 0;
    private static final Map<UUID, Long> seenPhraseStamp = new HashMap<>();
    private static final long ALIVE_MS = 35_000, BEAT_MS = 10_000, POLL_MS = 1_000, MAX_MS = 20_000, FADE_MS = 250;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    public record RemoteStyle(int aura, int wings, boolean auraEnabled, boolean wingsEnabled,
                              boolean hat, boolean headHalo, boolean halo, boolean orbit, boolean cape) {}
    private static final Map<UUID, RemoteStyle> styles = new HashMap<>();
    // Friend list published by each online client. A one-way local add is enough:
    // if A adds B, B can see A's cosmetics without having to add A back.
    private static final Map<UUID, Set<String>> sharedFriendLists = new HashMap<>();
    private record PendingAnim(UUID playerId, int type, String partner, int duo) {}
    public static final String[] DUO_NAMES = {"Концерт", "Танцевальный батл", "Победа", "Робот и шаффл"};
    public static final String[] DUO_ROLES = {"ты — гитарист, друг — танцор", "ты — диско, друг — флосс", "празднуете вместе", "ты — робот, друг — шаффл"};
    private static final int[] DUO_A = {100, 2, 3, 4}, DUO_B = {101, 5, 3, 1};
    private static String duoPartner = null;
    private static int duoIndex = -1;
    private static int lastAnimType = -1;
    private static long lastAnimStamp = System.currentTimeMillis();
    static { loadSyncConfig(); loadAccountSyncConfig(); }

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
    private static final Set<String> badgeNames = new HashSet<>();     // ники тех, кто играет через лаунчер Borsh (значок BV)
    private static final Map<UUID, String> users = new HashMap<>();     // кто сейчас в сети с Borsh Visual на этом сервере
    private static final Map<UUID, Integer> pets = new HashMap<>();     // их питомцы
    private static final Map<UUID, Integer> cosmetics = new HashMap<>(); // их косметические эффекты
    private static final Map<UUID, Map<String, Integer>> models = new HashMap<>(); // их 3D-аксессуары (слот -> номер в каталоге)
    private static final Map<UUID, Long> lastBeat = new HashMap<>(), lastChange = new HashMap<>(), seenT = new HashMap<>();
    private static String room = "";
    private static UUID self;
    private static boolean first = true, busy;
    private static long nextBeat, nextPoll, nextFriendSync;
    private static boolean friendsBusy;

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

    private static synchronized void loadAccountSyncConfig() {
        try {
            if (!Files.exists(ACCOUNT_SYNC_FILE)) return;
            JsonObject o = JsonParser.parseString(Files.readString(ACCOUNT_SYNC_FILE)).getAsJsonObject();
            ACCOUNT_API_URL = normalizeUrl(o.has("apiUrl") ? o.get("apiUrl").getAsString() : "");
            ACCOUNT_TOKEN = o.has("accessToken") ? o.get("accessToken").getAsString() : "";
            ACCOUNT_NAME = o.has("username") ? o.get("username").getAsString() : "";
            ACCOUNT_FRIEND_CODE = o.has("friendCode") ? o.get("friendCode").getAsString() : "";
            if (accountSyncConfigured()) syncStatus = "Синхронизация через аккаунт Borsh";
        } catch (Exception e) {
            ACCOUNT_API_URL = ACCOUNT_TOKEN = ACCOUNT_NAME = "";
            syncStatus = "Не удалось прочитать Borsh account session";
        }
    }

    private static boolean accountSyncConfigured() {
        return ACCOUNT_API_URL.startsWith("https://") && ACCOUNT_TOKEN.length() >= 30;
    }

    private static boolean hasSyncAuth() { return accountSyncConfigured() || !idToken.isEmpty(); }

    public static List<GraffitiStamp> graffitiStamps() {
        List<GraffitiStamp> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (localGraffiti != null && now - localGraffiti.stamp() < 15 * 60_000L) out.add(localGraffiti);
        for (var entry : remoteGraffiti.entrySet()) {
            GraffitiStamp stamp = entry.getValue();
            String name = users.get(entry.getKey());
            if (stamp != null && now - stamp.stamp() < 15 * 60_000L &&
                (Party.isMember(entry.getKey()) || isFriend(entry.getKey(), name))) out.add(stamp);
        }
        return out;
    }

    public static void sayPhrase(String phrase) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || phrase == null || !Arrays.asList(QUICK_PHRASES).contains(phrase)) return;
        long now = System.currentTimeMillis();
        if (now - lastPhraseStamp < 1800) { Hud.notify("Подожди немного", "Фразы можно отправлять раз в пару секунд"); return; }
        lastPhrase = phrase; lastPhraseStamp = now;
        JsonObject o = new JsonObject(); o.addProperty("q", phrase); o.addProperty("qt", now);
        send(mc, o.toString());
        Hud.notify("Фраза отправлена", phrase);
    }

    public static void placeGraffiti(int style) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK ||
            !(mc.crosshairTarget instanceof BlockHitResult hit)) {
            Hud.notify("Не удалось поставить граффити", "Наведи прицел на блок"); return;
        }
        long now = System.currentTimeMillis();
        if (localGraffiti != null && now - localGraffiti.stamp() < 2500) { Hud.notify("Подожди немного", "Граффити можно ставить раз в 2,5 секунды"); return; }
        BlockPos pos = hit.getBlockPos();
        localGraffiti = new GraffitiStamp(mc.world.getRegistryKey().getValue().toString(), pos.getX(), pos.getY(), pos.getZ(),
            hit.getSide().getId(), Math.floorMod(style, 4), now, mc.player.getUuid());
        JsonObject o = new JsonObject();
        o.addProperty("gx", pos.getX()); o.addProperty("gy", pos.getY()); o.addProperty("gz", pos.getZ());
        o.addProperty("gf", hit.getSide().getId()); o.addProperty("gi", Math.floorMod(style, 4));
        o.addProperty("gt", now); o.addProperty("gd", localGraffiti.dimension());
        send(mc, o.toString());
        Hud.notify("Граффити поставлено", "Метка синхронизируется с друзьями");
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
    public static boolean configured() { return accountSyncConfigured() || !URL.isEmpty() && !API_KEY.isEmpty(); }
    public static boolean usingBorshAccountSync() { return accountSyncConfigured(); }
    public static String accountFriendCode() { return ACCOUNT_FRIEND_CODE; }

    /** Add a friend by the stable Borsh account code through the short-lived game token. */
    public static void addFriendCode(String value) {
        var mc = MinecraftClient.getInstance();
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!accountSyncConfigured()) { Hud.notify("Аккаунт Borsh не подключён", "Войди через Borsh Launcher и перезапусти игру"); return; }
        if (!code.matches("BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}")) { Hud.notify("Неверный код", "Формат: BV-XXXX-XXXX-XXXX"); return; }
        JsonObject packet = new JsonObject(); packet.addProperty("code", code);
        HttpRequest req = HttpRequest.newBuilder(URI.create(ACCOUNT_API_URL + "/v1/friends"))
            .timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + ACCOUNT_TOKEN)
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(packet.toString())).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
            if (err != null || res == null) { Hud.notify("Не удалось добавить друга", "Нет соединения с сервером Borsh"); return; }
            try {
                JsonObject result = JsonParser.parseString(res.body()).getAsJsonObject();
                if (res.statusCode() < 200 || res.statusCode() >= 300 || !result.has("ok") || !result.get("ok").getAsBoolean()) {
                    String message = result.has("error") ? result.get("error").getAsString() : "Проверь код друга";
                    Hud.notify("Не удалось добавить", message); return;
                }
                JsonObject friend = result.getAsJsonObject("friend");
                String nick = friend.has("game_nick") ? friend.get("game_nick").getAsString() : friend.get("username").getAsString();
                if (Friends.NICK.matcher(nick).matches()) Friends.add(nick);
                nextBeat = 0;
                Hud.notify("Друг добавлен", nick + " теперь в твоём списке Borsh");
            } catch (RuntimeException ex) { Hud.notify("Ошибка ответа", "Сервер Borsh вернул некорректные данные"); }
        }));
    }


    /** Значок BV рядом с ником: у тех, кто играет через лаунчер Borsh (и у меня самого, если я вошёл в аккаунт). */
    public static net.minecraft.text.Text withBadge(net.minecraft.text.Text name) {
        if (name == null || !(accountSyncConfigured() || !badgeNames.isEmpty())) return name;
        String plain = name.getString();
        if (plain.isEmpty() || plain.charAt(0) == '\uE000') return name;
        var mc = MinecraftClient.getInstance();
        String lower = plain.toLowerCase(Locale.ROOT);
        boolean has = accountSyncConfigured() && mc.player != null && lower.contains(mc.player.getName().getString().toLowerCase(Locale.ROOT));
        if (!has) for (String n : badgeNames) if (lower.contains(n)) { has = true; break; }
        if (!has) return name;
        var badge = net.minecraft.text.Text.literal("\uE000").setStyle(net.minecraft.text.Style.EMPTY
            .withFont(net.minecraft.util.Identifier.of("borshvisual", "badge")));
        return net.minecraft.text.Text.empty().append(badge).append(" ").append(name);
    }

    private static boolean validType(int t) { return t >= 0 && t < NAMES.length || t == 100 || t == 101; }

    public static String typeName(int t) { return t == 100 ? "Гитарист" : t == 101 ? "Танцор концерта" : t >= 0 && t < NAMES.length ? NAMES[t] : "?"; }

    /** Можно ли мне видеть анимации этого игрока (я сам или друг с Borsh в сети). */
    public static boolean canSee(PlayerEntity p) { return visible(p); }

    private static void faceTowards(MinecraftClient mc, PlayerEntity other) {
        if (mc.player == null) return;
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-(other.getX() - mc.player.getX()), other.getZ() - mc.player.getZ())));
    }

    /** Совместная анимация: я играю свою роль, у друга она запустится сама. */
    public static void playDuo(int duo, PlayerEntity partner) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || duo < 0 || duo >= DUO_A.length) return;
        int type = DUO_A[duo];
        active.put(mc.player.getUuid(), new Anim(type));
        lastAnimType = type; lastAnimStamp = System.currentTimeMillis();
        duoPartner = partner.getUuid().toString(); duoIndex = duo;
        send(mc, "{\"e\":" + type + ",\"t\":" + lastAnimStamp + ",\"d\":\"" + duoPartner + "\",\"du\":" + duo + "}");
        faceTowards(mc, partner);
    }

    /** Значок BV перед текстом безусловно (для списков, где все — игроки Borsh). */
    public static net.minecraft.text.Text badged(net.minecraft.text.Text name) {
        var badge = net.minecraft.text.Text.literal("\uE000").setStyle(net.minecraft.text.Style.EMPTY
            .withFont(net.minecraft.util.Identifier.of("borshvisual", "badge")));
        return net.minecraft.text.Text.empty().append(badge).append(" ").append(name);
    }

    /** Я сейчас играю анимацию. */
    public static boolean dancing() {
        var mc = MinecraftClient.getInstance();
        Anim a = mc.player == null ? null : active.get(mc.player.getUuid());
        return a != null && a.stop == 0;
    }

    /** Добавить друга по нику игрока с Borsh (из списка «Borsh на сервере» или вручную). */
    public static void addFriendNick(String nick) {
        var mc = MinecraftClient.getInstance();
        if (!accountSyncConfigured()) { Hud.notify("Аккаунт Borsh не подключён", "Войди через Borsh Launcher и перезапусти игру"); return; }
        JsonObject packet = new JsonObject(); packet.addProperty("nick", nick);
        HttpRequest req = HttpRequest.newBuilder(URI.create(ACCOUNT_API_URL + "/v1/friends"))
            .timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + ACCOUNT_TOKEN)
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(packet.toString())).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
            if (err != null || res == null) { Hud.notify("Не удалось добавить друга", "Нет соединения с сервером Borsh"); return; }
            try {
                JsonObject result = JsonParser.parseString(res.body()).getAsJsonObject();
                if (res.statusCode() < 200 || res.statusCode() >= 300 || !result.has("ok") || !result.get("ok").getAsBoolean()) {
                    Hud.notify("Не удалось добавить", result.has("error") ? result.get("error").getAsString() : "Игрок не найден среди пользователей Borsh"); return;
                }
                JsonObject friend = result.getAsJsonObject("friend");
                String name = friend.has("game_nick") && !friend.get("game_nick").isJsonNull() ? friend.get("game_nick").getAsString() : friend.get("username").getAsString();
                if (Friends.NICK.matcher(name).matches()) Friends.add(name);
                nextBeat = 0;
                Hud.notify("Друг добавлен", name + " теперь в твоём списке Borsh");
            } catch (RuntimeException ex) { Hud.notify("Ошибка ответа", "Сервер Borsh вернул некорректные данные"); }
        }));
    }

    /** Remove by current game nick; server resolves it to the account record. */
    public static void removeFriendByNick(String nick) {
        var mc = MinecraftClient.getInstance();
        if (!accountSyncConfigured()) { Friends.remove(nick); return; }
        String safe = java.net.URLEncoder.encode(nick == null ? "" : nick, java.nio.charset.StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder(URI.create(ACCOUNT_API_URL + "/v1/friends/" + safe))
            .timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + ACCOUNT_TOKEN).DELETE().build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
            if (err != null || res == null || res.statusCode() < 200 || res.statusCode() >= 300) {
                Hud.notify("Не удалось удалить друга", "Проверь соединение с Borsh"); return;
            }
            Friends.remove(nick); nextBeat = 0; Hud.notify("Друг удалён", nick);
        }));
    }

    /** Called whenever the local list changes so the updated list is published on the next client tick. */
    public static void friendsChanged() { nextBeat = 0; }
    public static void partyChanged() { nextBeat = 0; }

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
            String hash = java.util.HexFormat.of().formatHex(digest, 0, 12);
            if (accountSyncConfigured()) return ACCOUNT_API_URL + "/v1/presence/" + hash;
            return URL + "/emotes/" + hash;
        } catch (Exception e) { return null; }
    }

    private static synchronized void ensureAuth() {
        if (accountSyncConfigured()) { syncStatus = "Синхронизация через аккаунт Borsh"; return; }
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
    /** 3D-аксессуары друга (слот -> номер в каталоге) или null, если ему нельзя их показывать. */
    public static Map<String, Integer> remoteModels(PlayerEntity p) { return visible(p) ? models.get(p.getUuid()) : null; }
    public static RemoteStyle remoteStyle(PlayerEntity p) {
        return p == null || !visible(p) ? null : styles.get(p.getUuid());
    }

    // ── команды игрока ──

    public static void play(int type) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || !validType(type)) return;
        duoPartner = null;
        active.put(mc.player.getUuid(), new Anim(type));
        lastAnimType = type; lastAnimStamp = System.currentTimeMillis();
        send(mc, "{\"e\":" + type + ",\"t\":" + lastAnimStamp + "}");
    }

    public static void stop(MinecraftClient mc) {
        var a = active.get(mc.player.getUuid());
        if (a == null || a.stop != 0) return;
        a.stop = System.currentTimeMillis();
        duoPartner = null;
        lastAnimType = -1; lastAnimStamp = a.stop;
        send(mc, "{\"e\":-1,\"t\":" + a.stop + "}");
    }

    /** Вызывается при выходе с сервера: убирает мою запись, чтобы друзья не видели меня «в сети». */
    public static void leave() {
        if (!room.isEmpty() && self != null && accountSyncConfigured()) {
            HTTP.sendAsync(HttpRequest.newBuilder(URI.create(room + "?player_uuid=" + self))
                .timeout(Duration.ofSeconds(5)).header("Authorization", "Bearer " + ACCOUNT_TOKEN).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        } else if (!room.isEmpty() && self != null && !idToken.isEmpty()) {
            HTTP.sendAsync(HttpRequest.newBuilder(authorizedUri(room + "/" + self + ".json"))
                .timeout(Duration.ofSeconds(5)).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        }
        forget();
        active.clear();
    }

    private static void send(MinecraftClient mc, String body) {
        String b = base(mc);
        if (b == null || !hasSyncAuth()) return;
        if (accountSyncConfigured()) {
            try {
                JsonObject packet = new JsonObject(); packet.addProperty("player_uuid", mc.player.getUuid().toString());
                packet.add("presence", JsonParser.parseString(body));
                HTTP.sendAsync(HttpRequest.newBuilder(URI.create(b)).timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + ACCOUNT_TOKEN).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(packet.toString())).build(), HttpResponse.BodyHandlers.discarding());
            } catch (RuntimeException ignored) { }
        } else {
            HTTP.sendAsync(HttpRequest.newBuilder(authorizedUri(b + "/" + mc.player.getUuid() + ".json"))
                .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.discarding());
        }
    }

    private static void syncAccountFriends(MinecraftClient mc) {
        if (!accountSyncConfigured() || friendsBusy) return;
        friendsBusy = true;
        HttpRequest request = HttpRequest.newBuilder(URI.create(ACCOUNT_API_URL + "/v1/friends"))
            .timeout(Duration.ofSeconds(6)).header("Authorization", "Bearer " + ACCOUNT_TOKEN).GET().build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
            friendsBusy = false;
            if (err != null || res == null || res.statusCode() != 200) return;
            try {
                JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                JsonArray array = root.getAsJsonArray("friends");
                List<String> names = new ArrayList<>();
                for (JsonElement element : array) {
                    if (!element.isJsonObject()) continue;
                    JsonObject entry = element.getAsJsonObject();
                    String nick = entry.has("game_nick") ? entry.get("game_nick").getAsString() : "";
                    if (nick.isBlank() && entry.has("username")) nick = entry.get("username").getAsString();
                    if (Friends.NICK.matcher(nick).matches()) names.add(nick);
                }
                Friends.replace(names);
                if (root.has("friend_code")) ACCOUNT_FRIEND_CODE = root.get("friend_code").getAsString();
            } catch (RuntimeException ignored) { }
        }));
    }

    private static void heartbeat(MinecraftClient mc) {
        Friends.reloadIfChanged();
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
        o.addProperty("cape", Config.ON[75]);
        o.add("mc", ModelCosmetics.slotsJson());
        if (lastPhraseStamp > 0) { o.addProperty("q", lastPhrase); o.addProperty("qt", lastPhraseStamp); }
        if (localGraffiti != null && System.currentTimeMillis() - localGraffiti.stamp() <= 15 * 60_000L) {
            o.addProperty("gx", localGraffiti.x()); o.addProperty("gy", localGraffiti.y()); o.addProperty("gz", localGraffiti.z());
            o.addProperty("gf", localGraffiti.face()); o.addProperty("gi", localGraffiti.style());
            o.addProperty("gt", localGraffiti.stamp()); o.addProperty("gd", localGraffiti.dimension());
        }
        Party.writePresence(o);
        // Publish the local friend list alongside presence. This makes visibility one-way:
        // when I add a player, that player can see my cosmetics even before adding me back.
        JsonArray friendNames = new JsonArray();
        for (String friend : Friends.names()) friendNames.add(normalizeNick(friend));
        o.add("f", friendNames);
        o.addProperty("e", lastAnimType);
        o.addProperty("t", lastAnimStamp);
        if (duoPartner != null) { o.addProperty("d", duoPartner); o.addProperty("du", duoIndex); }
        o.add("h", sv);
        send(mc, o.toString());
    }

    // ── кто виден ──

    /** Можно ли мне видеть питомца и анимации этого игрока: это я сам или друг с Borsh Visual в сети. */
    private static boolean visible(PlayerEntity p) {
        var me = MinecraftClient.getInstance().player;
        if (me != null && p.getUuid().equals(me.getUuid())) return true;
        return users.containsKey(p.getUuid()) && (isFriend(p.getUuid(), p.getName().getString()) || Party.isMember(p.getUuid()));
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
        users.clear(); badgeNames.clear(); pets.clear(); cosmetics.clear(); models.clear(); lastBeat.clear(); lastChange.clear(); seenT.clear();
        seenPhraseStamp.clear(); remoteGraffiti.clear();
        sharedFriendLists.clear();
        Party.clearRemote();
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
            if (hasSyncAuth()) {
                if (accountSyncConfigured() && now >= nextFriendSync) { nextFriendSync = now + 30_000; syncAccountFriends(mc); }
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
        if (!hasSyncAuth()) return;
        busy = true;
        HttpRequest.Builder request;
        if (accountSyncConfigured()) request = HttpRequest.newBuilder(URI.create(base)).timeout(Duration.ofSeconds(5))
            .header("Authorization", "Bearer " + ACCOUNT_TOKEN);
        else request = HttpRequest.newBuilder(authorizedUri(base + ".json")).timeout(Duration.ofSeconds(5));
        HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
            busy = false;
            if (err != null || res == null) { syncStatus = accountSyncConfigured() ? "Нет соединения с Borsh API" : "Нет соединения с Firebase"; return; }
            if (res.statusCode() == 200 && base.equals(room)) {
                syncStatus = accountSyncConfigured() ? "Синхронизация через аккаунт Borsh" : "Синхронизация подключена";
                String payload = res.body();
                if (accountSyncConfigured()) {
                    try {
                        JsonObject envelope = JsonParser.parseString(payload).getAsJsonObject();
                        payload = envelope.has("players") && envelope.get("players").isJsonObject()
                            ? envelope.getAsJsonObject("players").toString() : "{}";
                    } catch (RuntimeException ignored) { payload = "{}"; }
                }
                read(mc, payload);
            }
            else if (res.statusCode() == 401 || res.statusCode() == 403) syncStatus = accountSyncConfigured() ? "Сессия Borsh истекла — перезапусти лаунчер" : "Firebase DB: проверь правила доступа";
            else syncStatus = (accountSyncConfigured() ? "Borsh API" : "Firebase DB") + " error: " + res.statusCode();
        }));
    }

    private static void read(MinecraftClient mc, String body) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        Map<UUID, String> aliveUsers = new HashMap<>();
        Map<UUID, Integer> alivePets = new HashMap<>();
        Map<UUID, Integer> aliveCosmetics = new HashMap<>();
        Map<UUID, Map<String, Integer>> aliveModels = new HashMap<>();
        Map<UUID, RemoteStyle> aliveStyles = new HashMap<>();
        Map<UUID, Set<String>> aliveFriendLists = new HashMap<>();
        Map<UUID, Party.RemoteInfo> aliveParty = new HashMap<>();
        List<PendingAnim> pendingAnimations = new ArrayList<>();
        List<Map.Entry<UUID, String>> pendingPhrases = new ArrayList<>();
        Map<UUID, GraffitiStamp> aliveGraffiti = new HashMap<>();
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
                String remoteName = o.has("n") ? o.get("n").getAsString() : "";
                aliveUsers.put(id, remoteName);
                aliveParty.put(id, Party.readPresence(remoteName, o));
                alivePets.put(id, o.has("p") ? o.get("p").getAsInt() : 0);
                aliveModels.put(id, ModelCosmetics.parseSlots(o.get("mc")));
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
                    o.has("orbit") && o.get("orbit").getAsBoolean(),
                    o.has("cape") && o.get("cape").getAsBoolean()));
                try {
                    if (o.has("gd") && o.has("gx") && o.has("gy") && o.has("gz") && o.has("gf") && o.has("gi") && o.has("gt")) {
                        long stamp = o.get("gt").getAsLong();
                        if (now - stamp >= 0 && now - stamp <= 15 * 60_000L) aliveGraffiti.put(id, new GraffitiStamp(
                            o.get("gd").getAsString(), o.get("gx").getAsInt(), o.get("gy").getAsInt(), o.get("gz").getAsInt(),
                            Math.floorMod(o.get("gf").getAsInt(), 6), Math.floorMod(o.get("gi").getAsInt(), 4), stamp, id));
                    }
                } catch (RuntimeException ignored) { }
                if (o.has("q") && o.has("qt")) {
                    long phraseStamp = o.get("qt").getAsLong();
                    Long oldPhrase = seenPhraseStamp.put(id, phraseStamp);
                    String phrase = o.get("q").getAsString();
                    if (oldPhrase != null && oldPhrase.longValue() != phraseStamp && phrase.length() <= 64 && QUICK_PHRASES[0] != null)
                        pendingPhrases.add(Map.entry(id, phrase));
                    if (oldPhrase == null) seenPhraseStamp.put(id, phraseStamp);
                }

                if (!first && o.has("e") && (previousAnimationStamp == null || previousAnimationStamp.longValue() != animationStamp))
                    pendingAnimations.add(new PendingAnim(id, o.get("e").getAsInt(), o.has("d") ? o.get("d").getAsString() : "", o.has("du") ? o.get("du").getAsInt() : -1));
            }

            // Install the received friend lists before deciding which remote animation/cosmetics are visible.
            sharedFriendLists.clear();
            sharedFriendLists.putAll(aliveFriendLists);
            Party.replaceRemote(aliveParty);
            remoteGraffiti.clear(); remoteGraffiti.putAll(aliveGraffiti);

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
            badgeNames.clear(); for (String n : aliveUsers.values()) if (n != null && n.length() >= 3) badgeNames.add(n.toLowerCase(Locale.ROOT));
            pets.clear(); pets.putAll(alivePets);
            models.clear(); models.putAll(aliveModels);
            cosmetics.clear(); cosmetics.putAll(aliveCosmetics);
            styles.clear(); styles.putAll(aliveStyles);

            for (var event : pendingPhrases) {
                var phrasePlayer = mc.world.getPlayerByUuid(event.getKey());
                if (phrasePlayer != null && visible(phrasePlayer) && Config.ON[76])
                    Hud.notify(phrasePlayer.getName().getString(), event.getValue());
            }
            for (PendingAnim event : pendingAnimations) {
                var pl = mc.world.getPlayerByUuid(event.playerId());
                if (pl == null || !visible(pl)) continue;
                if (validType(event.type())) {
                    active.put(event.playerId(), new Anim(event.type()));
                    Hud.notify("Друг начал анимацию", pl.getName().getString() + " — " + typeName(event.type()));
                    if (event.duo() >= 0 && event.duo() < DUO_B.length && self != null && self.toString().equalsIgnoreCase(event.partner())) {
                        Hud.notify("Совместная анимация", pl.getName().getString() + " зовёт: " + DUO_NAMES[event.duo()]);
                        play(DUO_B[event.duo()]);
                        faceTowards(mc, pl);
                    }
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
