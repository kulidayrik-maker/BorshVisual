package ua.borsh;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * Синхронизация между игроками с Borsh Visual: присутствие, питомцы, косметика и анимации.
 * Чужие питомцы, косметика и анимации видны только друзьям (см. {@link Friends}), у которых тоже стоит Borsh Visual.
 */
public class Emotes {
    // Адрес Firebase Realtime Database, например "https://имя-default-rtdb.firebaseio.com"
    private static final String URL = "";
    public static final String[] NAMES = {"Махать", "Шаффл", "Диско", "Ура!", "Робот", "Флосс"};
    private static final long ALIVE_MS = 35_000, BEAT_MS = 10_000, POLL_MS = 1_000, MAX_MS = 20_000, FADE_MS = 250;
    private static final HttpClient HTTP = HttpClient.newHttpClient();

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

    public static boolean configured() { return !URL.isEmpty(); }

    private static String base(MinecraftClient mc) {
        var server = mc.getCurrentServerEntry();
        if (URL.isEmpty() || server == null) return null;
        return URL + "/emotes/" + Integer.toHexString(server.address.toLowerCase().hashCode());
    }

    // ── команды игрока ──

    public static void play(int type) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || type < 0 || type >= NAMES.length) return;
        active.put(mc.player.getUuid(), new Anim(type));
        send(mc, "{\"e\":" + type + ",\"t\":" + System.currentTimeMillis() + "}");
    }

    public static void stop(MinecraftClient mc) {
        var a = active.get(mc.player.getUuid());
        if (a == null || a.stop != 0) return;
        a.stop = System.currentTimeMillis();
        send(mc, "{\"e\":-1,\"t\":" + a.stop + "}");
    }

    /** Вызывается при выходе с сервера: убирает мою запись, чтобы друзья не видели меня «в сети». */
    public static void leave() {
        if (!room.isEmpty() && self != null) {
            HTTP.sendAsync(HttpRequest.newBuilder(URI.create(room + "/" + self + ".json"))
                .timeout(Duration.ofSeconds(5)).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        }
        forget();
        active.clear();
    }

    private static void send(MinecraftClient mc, String body) {
        String base = base(mc);
        if (base == null) return;
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + "/" + mc.player.getUuid() + ".json"))
            .timeout(Duration.ofSeconds(5)).method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.discarding());
    }

    private static void heartbeat(MinecraftClient mc) {
        JsonObject o = new JsonObject(), sv = new JsonObject();
        sv.addProperty(".sv", "timestamp");
        o.addProperty("n", mc.player.getName().getString());
        o.addProperty("p", Borsh.pet);
        o.addProperty("c", Borsh.cosmetic);
        o.add("h", sv);
        send(mc, o.toString());
    }

    // ── кто виден ──

    /** Можно ли мне видеть питомца и анимации этого игрока: это я сам или друг с Borsh Visual в сети. */
    private static boolean visible(PlayerEntity p) {
        var me = MinecraftClient.getInstance().player;
        if (me != null && p.getUuid().equals(me.getUuid())) return true;
        return users.containsKey(p.getUuid()) && Friends.has(p.getName().getString());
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
            if (n != null && !Friends.has(n) && !(mc.player != null && id.equals(mc.player.getUuid()))) out.add(n);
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
        active.keySet().removeIf(id -> !id.equals(self));
    }

    public static void tick(MinecraftClient mc) {
        self = mc.player.getUuid();
        long now = System.currentTimeMillis();
        String base = base(mc);
        if (base == null) {
            if (!room.isEmpty()) forget();
        } else {
            if (!base.equals(room)) { forget(); room = base; }
            if (now >= nextBeat) { nextBeat = now + BEAT_MS; heartbeat(mc); }
            if (!busy && now >= nextPoll) { nextPoll = now + POLL_MS; poll(mc, base); }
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
        }
    }

    private static void poll(MinecraftClient mc, String base) {
        busy = true;
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + ".json")).timeout(Duration.ofSeconds(5)).build(),
            HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
                busy = false;
                if (err == null && res.statusCode() == 200 && base.equals(room)) read(mc, res.body());
            }));
    }

    private static void read(MinecraftClient mc, String body) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        Map<UUID, String> aliveUsers = new HashMap<>();
        Map<UUID, Integer> alivePets = new HashMap<>();
        Map<UUID, Integer> aliveCosmetics = new HashMap<>();
        try {
            JsonElement root = JsonParser.parseString(body);
            if (root.isJsonObject()) for (var en : root.getAsJsonObject().entrySet()) {
                if (!en.getValue().isJsonObject()) continue;
                UUID id;
                try { id = UUID.fromString(en.getKey()); } catch (IllegalArgumentException ex) { continue; }
                JsonObject o = en.getValue().getAsJsonObject();
                if (!o.has("h")) continue;
                // «в сети» = пульс (h) менялся за последние 35 секунд; часы разных компьютеров не сравниваем
                long h = o.get("h").getAsLong();
                Long old = lastBeat.put(id, h);
                if (old == null || old != h) lastChange.put(id, now);
                boolean alive = now - lastChange.get(id) <= ALIVE_MS;

                Long prevT = null;
                long t = 0;
                if (o.has("t") && o.has("e")) { t = o.get("t").getAsLong(); prevT = seenT.put(id, t); }
                if (!alive || id.equals(self)) continue;
                aliveUsers.put(id, o.has("n") ? o.get("n").getAsString() : "");
                alivePets.put(id, o.has("p") ? o.get("p").getAsInt() : 0);
                aliveCosmetics.put(id, o.has("c") ? Math.max(0, Math.min(5, o.get("c").getAsInt())) : 0);

                if (!first && o.has("e") && (prevT == null || prevT != t)) {
                    var pl = mc.world.getPlayerByUuid(id);
                    int type = o.get("e").getAsInt();
                    if (pl == null || !Friends.has(pl.getName().getString())) continue;      // анимации видят только друзья
                    if (type >= 0 && type < NAMES.length) {
                        active.put(id, new Anim(type));
                        Hud.notify("Друг начал анимацию", pl.getName().getString() + " — " + NAMES[type]);
                    } else { var a = active.get(id); if (a != null && a.stop == 0) a.stop = now; }
                }
            }
            if (!first) {
                for (var entry : aliveUsers.entrySet()) {
                    if (Friends.has(entry.getValue()) && !users.containsKey(entry.getKey()))
                        Hud.notify("Друг в сети", entry.getValue() + " подключился к Borsh Visual");
                }
                for (var entry : users.entrySet()) {
                    if (Friends.has(entry.getValue()) && !aliveUsers.containsKey(entry.getKey()))
                        Hud.notify("Друг вышел", entry.getValue() + " больше не в сети");
                }
            }
            first = false;
            users.clear(); users.putAll(aliveUsers);
            pets.clear(); pets.putAll(alivePets);
            cosmetics.clear(); cosmetics.putAll(aliveCosmetics);
            active.keySet().removeIf(id -> !id.equals(self) && !users.containsKey(id));
        } catch (RuntimeException ex) { ex.printStackTrace(); }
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
