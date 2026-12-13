package ua.borsh;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import java.net.URI;
import java.net.http.*;
import java.util.*;

public class Emotes {
    // Адрес Firebase Realtime Database, например "https://имя-default-rtdb.firebaseio.com"
    private static final String URL = "";
    public static final String[] NAMES = {"Сердечки", "Борщ-вихрь", "Музыка", "Крылья"};
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Map<UUID, int[]> active = new HashMap<>();
    private static final Map<String, Long> seen = new HashMap<>();
    private static String room = "";
    private static boolean first = true, busy;
    private static int ticks;

    public static void play(int type) {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        active.put(mc.player.getUuid(), new int[]{type, 0});
        String base = base(mc);
        if (base == null) return;
        String body = "{\"e\":" + type + ",\"t\":" + System.currentTimeMillis() + "}";
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + "/" + mc.player.getUuid() + ".json"))
            .PUT(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.discarding());
    }

    private static String base(MinecraftClient mc) {
        var server = mc.getCurrentServerEntry();
        if (URL.isEmpty() || server == null) return null;
        return URL + "/emotes/" + Integer.toHexString(server.address.toLowerCase().hashCode());
    }

    public static void tick(MinecraftClient mc) {
        String base = base(mc);
        if (base != null && !busy && ++ticks % 30 == 0) {
            if (!base.equals(room)) { room = base; first = true; seen.clear(); }
            busy = true;
            HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + ".json")).timeout(java.time.Duration.ofSeconds(5)).build(),
                HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> mc.execute(() -> {
                    busy = false;
                    if (err == null && res.statusCode() == 200) read(mc, res.body());
                }));
        }
        for (var it = active.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var p = mc.world.getPlayerByUuid(e.getKey());
            int[] a = e.getValue();
            if (p == null || ++a[1] > 60) { it.remove(); continue; }
            double x = p.getX(), y = p.getY(), z = p.getZ(), k = a[1] * 0.3;
            if (a[0] == 0 && a[1] % 4 == 0)
                mc.world.addParticle(ParticleTypes.HEART, x + Math.cos(k) * 0.8, y + 2, z + Math.sin(k) * 0.8, 0, 0, 0);
            if (a[0] == 1) for (int i = 0; i < 3; i++) {
                double r = k + i * 2.094;
                dust(mc, x + Math.cos(r), y + (a[1] % 30) / 14.0, z + Math.sin(r), i == 2 ? 0x5FBF4A : 0xC2185B);
            }
            if (a[0] == 2 && a[1] % 3 == 0)
                mc.world.addParticle(ParticleTypes.NOTE, x + Math.cos(k), y + 2.1, z + Math.sin(k), a[1] / 24.0, 0, 0);
            if (a[0] == 3 && a[1] % 2 == 0) {
                double yaw = Math.toRadians(p.getBodyYaw()), flap = 1 + Math.sin(k) * 0.15;
                for (int s = -1; s <= 1; s += 2) for (int i = 1; i <= 8; i++) {
                    double side = s * i * 0.14 * flap, back = 0.3 + i * 0.02;
                    dust(mc, x + Math.cos(yaw) * side + Math.sin(yaw) * back, y + 1.2 + Math.sin(i * 0.4) * 0.6,
                        z + Math.sin(yaw) * side - Math.cos(yaw) * back, Config.color());
                }
            }
        }
    }

    private static void read(MinecraftClient mc, String body) {
        if (mc.player == null) return;
        try {
            JsonElement root = JsonParser.parseString(body);
            if (root.isJsonObject()) for (var e : root.getAsJsonObject().entrySet()) {
                var o = e.getValue().getAsJsonObject();
                Long time = o.get("t").getAsLong(), old = seen.put(e.getKey(), time);
                UUID id = UUID.fromString(e.getKey());
                int type = o.get("e").getAsInt();
                if (!first && !time.equals(old) && !id.equals(mc.player.getUuid()) && type >= 0 && type < NAMES.length)
                    active.put(id, new int[]{type, 0});
            }
            first = false;
        } catch (RuntimeException ex) { ex.printStackTrace(); }
    }

    private static void dust(MinecraftClient mc, double x, double y, double z, int color) {
        mc.world.addParticle(new DustParticleEffect(color, 0.8f), x, y, z, 0, 0, 0);
    }
}
