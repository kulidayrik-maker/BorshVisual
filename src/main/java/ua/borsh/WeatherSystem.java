package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.util.math.Box;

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
    private static final double[] PUDDLE_X = new double[9], PUDDLE_Y = new double[9], PUDDLE_Z = new double[9];
    private static final double[] PUDDLE_RX = new double[9], PUDDLE_RZ = new double[9];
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
    public static synchronized void setEnabled(boolean value) {
        enabled = value;
        save();
    }
    public static synchronized void toggle() { setEnabled(!enabled); }
    public static synchronized void togglePuddles() { puddles = !puddles; save(); }
    public static synchronized void cycleIntensity() { intensity = intensity % 3 + 1; save(); }

    /** Called once from the AFTER_ENTITIES world pass; bounded work scales down with FPS profile. */
    public static void render(MinecraftClient mc, MatrixStack matrices, VertexConsumer out, VertexConsumer surface) {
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
        int puddleBudget = PerformanceOptimizer.enabled() && PerformanceOptimizer.profile() == PerformanceOptimizer.Profile.ULTRA ? 0 : (level == 3 ? 8 : 6);
        if (puddleBudget == 0) return;
        refreshPuddles(mc, (int)Math.floor(px), (int)Math.floor(pz), tick);
        int count = Math.min(puddleCount, puddleBudget);
        for (int i = 0; i < count; i++) {
            double cx = PUDDLE_X[i], sy = PUDDLE_Y[i], cz = PUDDLE_Z[i];
            double radiusX = PUDDLE_RX[i], radiusZ = PUDDLE_RZ[i];
            // Thin, broad wet film: dark transparent water tint, irregular soft edge and two restrained reflections.
            // No block changes, shaders or particle entities are created.
            double wobble = Math.sin(tick * .035 + cx * 1.7 + cz) * .012;
            drawPool(surface, matrices.peek(), cx, sy + .001 + wobble, cz, radiusX, radiusZ, tick, i);
            double shimmer = .22 + .30 * Math.abs(Math.sin(tick * .028 + cx * .7 + cz));
            line(out, matrices.peek(), cx - radiusX * .50, sy + .003 + wobble, cz - radiusZ * .23,
                cx - radiusX * .10, sy + .003 + wobble, cz - radiusZ * .16, alpha(0xBFC8D4E5, shimmer));
            line(out, matrices.peek(), cx + radiusX * .12, sy + .003 + wobble, cz + radiusZ * .22,
                cx + radiusX * .42, sy + .003 + wobble, cz + radiusZ * .12, alpha(0x8FAFC8E0, shimmer * .72));
            // Broken, very fine ripples rather than a bright neon outline.
            double ripple = .72 + .08 * Math.sin(tick * .022 + i);
            arc(out, matrices.peek(), cx, sy + .004 + wobble, cz, radiusX * ripple, radiusZ * ripple,
                0x405C718B, 18, .72, 1.45, i * .8);
        }
    }

    /** Block lookups are cached for ten ticks; the render callback never scans the world every frame. */
    private static void refreshPuddles(MinecraftClient mc, int playerX, int playerZ, long tick) {
        if (puddleCacheValid && cachedWorld == mc.world && playerX == cachedPlayerX && playerZ == cachedPlayerZ
                && tick >= lastPuddleRefresh && tick - lastPuddleRefresh < 10) return;
        cachedWorld = mc.world; cachedPlayerX = playerX; cachedPlayerZ = playerZ;
        lastPuddleRefresh = tick; puddleCount = 0; puddleCacheValid = true;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int radius = 6;
        // Scan from the player's nearest blocks outward. The old x/z nested scan filled
        // puddles on one far corner first, leaving the surface around the player dry.
        for (int ring = 0; ring <= radius && puddleCount < PUDDLE_X.length; ring++) {
            for (int dx = -ring; dx <= ring && puddleCount < PUDDLE_X.length; dx++) {
                for (int dz = -ring; dz <= ring && puddleCount < PUDDLE_X.length; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring || dx * dx + dz * dz > radius * radius) continue;
                    int hash = Math.floorMod(dx * 73471 + dz * 9127 + (int)(tick / 100), 11);
                    if (hash > 4) continue;
                    int bx = playerX + dx, bz = playerZ + dz;
                    int topY = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
                    pos.set(bx, topY - 1, bz);
                    var state = mc.world.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty() || !state.isSolidBlock(mc.world, pos)) continue;
                    var shape = state.getOutlineShape(mc.world, pos);
                    if (shape.isEmpty()) continue;
                    Box bounds = shape.getBoundingBox();
                    // Match the real collision/outline top: slabs and stairs must not float at blockY+1.
                    double surfaceY = pos.getY() + bounds.maxY;
                    int i = puddleCount++;
                    PUDDLE_X[i] = bx + (bounds.minX + bounds.maxX) * .5;
                    PUDDLE_Y[i] = surfaceY + .006;
                    PUDDLE_Z[i] = bz + (bounds.minZ + bounds.maxZ) * .5;
                    double surfaceWidth = Math.max(.18, bounds.maxX - bounds.minX);
                    double surfaceDepth = Math.max(.18, bounds.maxZ - bounds.minZ);
                    PUDDLE_RX[i] = Math.min(.47, surfaceWidth * (.48 + fract(Math.sin(bx * 12.9898 + bz * 78.233) * 43758.5) * .18));
                    PUDDLE_RZ[i] = Math.min(.47, surfaceDepth * (.42 + fract(Math.sin(bx * 39.346 + bz * 11.135) * 96321.9) * .18));
                }
            }
        }
    }


    private static void drawPool(VertexConsumer out, MatrixStack.Entry entry, double x, double y, double z,
                                 double rx, double rz, long tick, int seed) {
        final int segments = 22;
        // Base water tint, almost transparent so the original block texture remains visible through it.
        fan(out, entry, x, y, z, rx, rz, segments, 0x4C253443, 0x542B4050, tick, seed, 1.0);
        // Inner body is slightly darker and smaller, creating the depth seen in the reference image.
        fan(out, entry, x, y + .0007, z, rx * .80, rz * .78, segments, 0x3B101B27, 0x421A2A38, tick, seed + 17, .78);
    }

    private static void fan(VertexConsumer out, MatrixStack.Entry entry, double x, double y, double z,
                            double rx, double rz, int segments, int centerColor, int rimColor,
                            long tick, int seed, double scale) {
        put(out, entry, x, y, z, centerColor);
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2.0 * i / segments;
            double irregular = .91 + .055 * Math.sin(a * 3 + seed * .7) + .035 * Math.sin(a * 5 + seed * .23)
                    + .018 * Math.sin(tick * .012 + a * 2 + seed);
            double px = x + Math.cos(a) * rx * irregular * scale;
            double pz = z + Math.sin(a) * rz * irregular * scale;
            put(out, entry, px, y + Math.sin(a * 2 + seed) * .00015, pz, rimColor);
        }
    }

    private static void put(VertexConsumer out, MatrixStack.Entry entry, double x, double y, double z, int color) {
        out.vertex(entry, (float)x, (float)y, (float)z)
            .color((color >>> 16) & 255, (color >>> 8) & 255, color & 255, (color >>> 24) & 255)
            .normal(entry, 0, 1, 0);
    }

    private static void arc(VertexConsumer out, MatrixStack.Entry entry, double x, double y, double z,
                            double rx, double rz, int color, int segments, double from, double to, double rotation) {
        double last = from;
        for (int i = 1; i <= segments; i++) {
            double angle = from + (to - from) * i / segments;
            double a = angle + rotation;
            double b = last + rotation;
            line(out, entry, x + Math.cos(b) * rx, y, z + Math.sin(b) * rz,
                x + Math.cos(a) * rx, y, z + Math.sin(a) * rz, color);
            last = angle;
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
