package ua.borsh;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Party state piggybacks on the existing per-server Firebase presence relay. */
public final class Party {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile String inviteCode = "";
    private static volatile boolean ready;
    private static volatile Marker ownMarker;
    private static final Map<UUID, RemoteInfo> REMOTE = new ConcurrentHashMap<>();
    private static final long MARKER_LIFETIME_MS = 5 * 60 * 1000L;

    public record RemoteInfo(String name, String code, boolean ready, Marker marker) {}
    public record Marker(UUID playerId, String playerName, String dimension,
                         double x, double y, double z, long createdAt, boolean local) {}
    private Party() {}

    public static synchronized String create() {
        StringBuilder b = new StringBuilder(6);
        for (int i = 0; i < 6; i++) b.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        inviteCode = b.toString();
        ready = false;
        Emotes.partyChanged();
        Hud.notify("Party создана", "Код приглашения: BV-" + inviteCode);
        return displayCode();
    }

    public static synchronized boolean join(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT)
            .replace("BV-", "").replace("-", "").replace(" ", "");
        if (!v.matches("[A-HJ-NP-Z2-9]{6}")) return false;
        inviteCode = v;
        ready = false;
        Emotes.partyChanged();
        Hud.notify("Party", "Ты присоединился по коду BV-" + inviteCode);
        return true;
    }

    public static synchronized void leave() {
        inviteCode = "";
        ready = false;
        ownMarker = null;
        Emotes.partyChanged();
        Hud.notify("Party", "Ты покинул группу");
    }

    public static String code() { return inviteCode; }
    public static String displayCode() { return inviteCode.isEmpty() ? "—" : "BV-" + inviteCode; }
    public static boolean active() { return !inviteCode.isEmpty(); }
    public static boolean hasOwnMarker() { return ownMarker != null; }
    public static boolean ready() { return ready; }
    public static synchronized void toggleReady() { ready = !ready; Emotes.partyChanged(); }

    public static void markCurrentTarget(MinecraftClient mc) {
        if (mc == null || mc.player == null || mc.world == null) return;
        HitResult hit = mc.crosshairTarget;
        if (hit == null) {
            Hud.notify("Метка не поставлена", "Наведи прицел на место и нажми колесо мыши");
            return;
        }
        // MISS still carries the end point of the current ray, so players can mark open space too.
        Vec3d pos = hit.getPos();
        if (hit instanceof BlockHitResult block) {
            BlockPos p = block.getBlockPos();
            pos = new Vec3d(p.getX() + .5, p.getY() + .08, p.getZ() + .5);
        } else if (hit instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            pos = new Vec3d(entity.getX(), entity.getY() + entity.getHeight() + .12, entity.getZ());
        }
        ownMarker = new Marker(mc.player.getUuid(), mc.player.getName().getString(),
            mc.world.getRegistryKey().getValue().toString(), pos.x, pos.y, pos.z,
            System.currentTimeMillis(), true);
        Emotes.partyChanged();
        Hud.notify("Метка поставлена", String.format(Locale.ROOT, "X %.1f  Y %.1f  Z %.1f", pos.x, pos.y, pos.z));
    }

    public static synchronized void clearMarker() {
        ownMarker = null;
        Emotes.partyChanged();
        Hud.notify("Метка удалена");
    }

    static void writePresence(JsonObject o) {
        o.addProperty("pc", inviteCode);
        o.addProperty("pr", ready);
        Marker marker = ownMarker;
        if (marker != null && System.currentTimeMillis() - marker.createdAt() <= MARKER_LIFETIME_MS) {
            o.addProperty("md", marker.dimension());
            o.addProperty("mx", marker.x());
            o.addProperty("my", marker.y());
            o.addProperty("mz", marker.z());
            o.addProperty("mt", marker.createdAt());
        } else {
            o.add("md", JsonNull.INSTANCE); o.add("mx", JsonNull.INSTANCE);
            o.add("my", JsonNull.INSTANCE); o.add("mz", JsonNull.INSTANCE);
            o.add("mt", JsonNull.INSTANCE);
        }
    }

    static RemoteInfo readPresence(String name, JsonObject o) {
        String code = o.has("pc") && o.get("pc").isJsonPrimitive() ? o.get("pc").getAsString() : "";
        if (!code.matches("[A-HJ-NP-Z2-9]{6}")) code = "";
        boolean isReady = o.has("pr") && o.get("pr").isJsonPrimitive() && o.get("pr").getAsBoolean();
        Marker marker = null;
        try {
            if (o.has("md") && o.has("mx") && o.has("my") && o.has("mz") && o.has("mt") &&
                !o.get("md").isJsonNull() && !o.get("mt").isJsonNull()) {
                long stamp = o.get("mt").getAsLong();
                long age = System.currentTimeMillis() - stamp;
                if (age >= -60_000 && age <= MARKER_LIFETIME_MS) {
                    marker = new Marker(null, name, o.get("md").getAsString(), o.get("mx").getAsDouble(),
                        o.get("my").getAsDouble(), o.get("mz").getAsDouble(), stamp, false);
                }
            }
        } catch (RuntimeException ignored) { }
        return new RemoteInfo(name == null ? "Игрок" : name, code, isReady, marker);
    }

    static void replaceRemote(Map<UUID, RemoteInfo> values) {
        REMOTE.clear();
        REMOTE.putAll(values);
    }
    static void clearRemote() { REMOTE.clear(); }

    public static boolean isMember(UUID id) {
        if (!active() || id == null) return false;
        RemoteInfo info = REMOTE.get(id);
        return info != null && inviteCode.equals(info.code());
    }

    public static List<String> members() {
        List<String> names = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && active()) names.add(mc.player.getName().getString() + (ready ? "  ✓" : ""));
        if (active()) for (RemoteInfo info : REMOTE.values()) {
            if (inviteCode.equals(info.code())) names.add(info.name() + (info.ready() ? "  ✓" : ""));
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public static int remoteMemberCount() {
        if (!active()) return 0;
        int count = 0;
        for (RemoteInfo info : REMOTE.values()) if (inviteCode.equals(info.code())) count++;
        return count;
    }

    public static List<Marker> markers(String dimension) {
        List<Marker> result = new ArrayList<>();
        long now = System.currentTimeMillis();
        Marker local = ownMarker;
        if (local != null && local.dimension().equals(dimension) && now - local.createdAt() <= MARKER_LIFETIME_MS)
            result.add(local);
        if (active()) for (RemoteInfo info : REMOTE.values()) {
            Marker marker = info.marker();
            if (marker != null && inviteCode.equals(info.code()) && marker.dimension().equals(dimension) &&
                now - marker.createdAt() <= MARKER_LIFETIME_MS) result.add(marker);
        }
        return result;
    }
}
