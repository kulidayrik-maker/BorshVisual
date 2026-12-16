package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.Properties;

/** Lightweight client-only blue rain and wet-surface visuals. Does not alter world weather or blocks. */
public final class WeatherSystem {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-weather.properties");
    private static boolean enabled;
    private static boolean puddles = true;
    private static int intensity = 2; // 1 light, 2 medium, 3 heavy
    private static final double[] PUDDLE_X = new double[8], PUDDLE_Y = new double[8], PUDDLE_Z = new double[8];
    private static final double[] PUDDLE_RX = new double[8], PUDDLE_RZ = new double[8];
    private static int puddleCount, cachedPlayerX = Integer.MIN_VALUE, cachedPlayerZ = Integer.MIN_VALUE;
    private static long lastPuddleRefresh = Long.MIN_VALUE;
    private static boolean puddleCacheValid;
    private static Object cachedWorld;

    private WeatherSystem() {}

    public static synchronized void load() {
        if (!Files.isRegularFile(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
            enabled = Boolean.parseBoolean(p.getProperty("enabled", "false"));
            puddles = Boolean.parseBoolean(p.getProperty("puddles", "true"));
            try { intensity = Math.max(1, Math.min(3, Integer.parseInt(p.getProperty("intensity", "2")))); }
            catch (NumberFormatException ignored) { intensity = 2; }
        } catch (IOException e) { System.err.println("[BorshVisual] Weather config read failed: " + e); }
    }

    private static synchronized void save() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("puddles", Boolean.toString(puddles));
        p.setProperty("intensity", Integer.toString(intensity));
        Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, "BorshVisual Weather"); }
            try { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { System.err.println("[BorshVisual] Weather config save failed: " + e); }
    }

    public static synchronized boolean enabled() { return enabled; }
    public static synchronized boolean puddles() { return puddles; }
    public static synchronized int intensity() { return intensity; }
    public static synchronized void toggle() { enabled = !enabled; save(); }
    public static synchronized void togglePuddles() { puddles = !puddles; save(); }
    public static synchronized void cycleIntensity() { intensity = intensity % 3 + 1; save(); }

    /** Called once from the AFTER_ENTITIES world pass; bounded work scales down with FPS profile. */
    public static void render(MinecraftClient mc, MatrixStack matrices, VertexConsumer out) {
        if (!enabled() || mc.player == null || mc.world == null || PerformanceOptimizer.quality() < .01f) return;
        var player = mc.player;
        long tick = mc.world.getTime();
        int level = intensity();
        int drops = PerformanceOptimizer.particleBudget(level * 34);
        double px = player.getX(), py = player.getY(), pz = player.getZ();

        // Deterministic streak positions avoid per-frame Random allocations and particle entities.
        for (int i = 0; i < drops; i++) {
            double seed = i * 127.1 + 311.7;
            double ox = fract(Math.sin(seed) * 43758.5453) * 22.0 - 11.0;
            double oz = fract(Math.sin(seed + 19.19) * 24634.6345) * 22.0 - 11.0;
            double phase = fract((tick * (0.012 + level * 0.006) + i * .173)) * 13.0;
            double x = px + ox, z = pz + oz;
            double y = py + 7.0 - phase;
            double drift = .10 + level * .035;
            line(out, matrices.peek(), x, y, z,
                x + drift, y - (.24 + level * .09), z + drift * .35,
                level == 3 ? 0xA65AAEFF : 0x9953A9FF);
        }

        if (!puddles() || PerformanceOptimizer.quality() < .48f) return;
        int puddleBudget = PerformanceOptimizer.profile() == PerformanceOptimizer.Profile.ULTRA ? 0 : (level == 3 ? 8 : 6);
        if (puddleBudget == 0) return;
        refreshPuddles(mc, (int)Math.floor(px), (int)Math.floor(pz), tick);
        int count = Math.min(puddleCount, puddleBudget);
        for (int i = 0; i < count; i++) {
            double cx = PUDDLE_X[i], sy = PUDDLE_Y[i], cz = PUDDLE_Z[i];
            double radiusX = PUDDLE_RX[i], radiusZ = PUDDLE_RZ[i];
            // A handful of translucent scan lines gives the puddle a visible wet fill without quads or textures.
            for (int band = -3; band <= 3; band++) {
                double t = band / 4.0;
                double half = radiusX * Math.sqrt(Math.max(0.0, 1.0 - t * t));
                if (half > .015) line(out, matrices.peek(), cx - half, sy, cz + radiusZ * t,
                    cx + half, sy, cz + radiusZ * t, 0x3D559EFF);
            }
            ellipse(out, matrices.peek(), cx, sy + .001, cz, radiusX, radiusZ, 0xA65FADFF, 14);
            double shimmer = .35 + .65 * Math.abs(Math.sin(tick * .045 + cx * .7 + cz));
            line(out, matrices.peek(), cx - radiusX * .35, sy + .002, cz - radiusZ * .15,
                cx + radiusX * .30, sy + .002, cz + radiusZ * .10, alpha(0xB9B8E9FF, shimmer));
        }
    }

    /** Block lookups are cached for ten ticks; the render callback never scans the world every frame. */
    private static void refreshPuddles(MinecraftClient mc, int playerX, int playerZ, long tick) {
        if (puddleCacheValid && cachedWorld == mc.world && playerX == cachedPlayerX && playerZ == cachedPlayerZ
                && tick >= lastPuddleRefresh && tick - lastPuddleRefresh < 10) return;
        cachedWorld = mc.world; cachedPlayerX = playerX; cachedPlayerZ = playerZ;
        lastPuddleRefresh = tick; puddleCount = 0; puddleCacheValid = true;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int radius = 5;
        for (int dx = -radius; dx <= radius && puddleCount < PUDDLE_X.length; dx++) {
            for (int dz = -radius; dz <= radius && puddleCount < PUDDLE_X.length; dz++) {
                int hash = Math.floorMod(dx * 73471 + dz * 9127 + (int)(tick / 80), 7);
                if (hash > 1 || dx * dx + dz * dz > radius * radius) continue;
                int bx = playerX + dx, bz = playerZ + dz;
                int topY = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
                pos.set(bx, topY - 1, bz);
                var state = mc.world.getBlockState(pos);
                if (state.isAir() || !state.getFluidState().isEmpty() || !state.isSolidBlock(mc.world, pos)) continue;
                int i = puddleCount++;
                PUDDLE_X[i] = bx + .5; PUDDLE_Y[i] = topY + .008; PUDDLE_Z[i] = bz + .5;
                PUDDLE_RX[i] = .20 + fract(Math.sin(bx * 12.9898 + bz * 78.233) * 43758.5) * .19;
                PUDDLE_RZ[i] = .13 + fract(Math.sin(bx * 39.346 + bz * 11.135) * 96321.9) * .18;
            }
        }
    }

    private static double fract(double x) { return x - Math.floor(x); }
    private static int alpha(int color, double factor) { return (color & 0x00FFFFFF) | ((int)(((color >>> 24) & 255) * factor) << 24); }
    private static void ellipse(VertexConsumer out, MatrixStack.Entry entry, double x, double y, double z,
                                double rx, double rz, int color, int segments) {
        double lastX = x + rx, lastZ = z;
        for (int i = 1; i <= segments; i++) {
            double a = Math.PI * 2 * i / segments;
            double nx = x + Math.cos(a) * rx, nz = z + Math.sin(a) * rz;
            line(out, entry, lastX, y, lastZ, nx, y, nz, color);
            lastX = nx; lastZ = nz;
        }
    }
    private static void line(VertexConsumer out, MatrixStack.Entry entry,
                             double x1, double y1, double z1, double x2, double y2, double z2, int color) {
        out.vertex(entry, (float)x1, (float)y1, (float)z1)
            .color((color >>> 16) & 255, (color >>> 8) & 255, color & 255, (color >>> 24) & 255)
            .normal(entry, 0, 1, 0);
        out.vertex(entry, (float)x2, (float)y2, (float)z2)
            .color((color >>> 16) & 255, (color >>> 8) & 255, color & 255, (color >>> 24) & 255)
            .normal(entry, 0, 1, 0);
    }
}
