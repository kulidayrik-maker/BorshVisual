package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.io.*;
import java.util.*;

/** Real client-side performance controls and frame-time telemetry (no fabricated FPS values). */
public final class PerformanceOptimizer {
    public enum Profile { BALANCED, PERFORMANCE, COMPETITIVE, ULTRA, CUSTOM }
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-performance.properties");
    private static final long[] FRAME_NS = new long[3600]; // up to 60 s at 60 FPS
    private static int cursor, samples;
    private static long lastFrame;
    private static Profile profile = Profile.PERFORMANCE;
    private static boolean smart = false;
    private static float adaptiveScale = 1.0f;
    private static long lastAdaptiveChange;
    private PerformanceOptimizer() {}

    public static synchronized void load() {
        if (!Files.isRegularFile(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
            try { profile = Profile.valueOf(p.getProperty("profile", "PERFORMANCE")); }
            catch (IllegalArgumentException ignored) { profile = Profile.BALANCED; }
            smart = Boolean.parseBoolean(p.getProperty("smart", "false"));
        } catch (IOException e) { System.err.println("[BorshVisual] Performance config read failed: " + e); }
    }
    public static synchronized void save() {
        Properties p = new Properties(); p.setProperty("profile", profile.name()); p.setProperty("smart", Boolean.toString(smart));
        Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, "BorshVisual Performance"); }
            try { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { System.err.println("[BorshVisual] Performance config save failed: " + e); }
    }
    public static synchronized void setProfile(Profile value) { profile = value == null ? Profile.BALANCED : value; adaptiveScale = 1f; save(); }
    public static synchronized Profile profile() { return profile; }
    public static synchronized void resetAdaptiveQuality() { adaptiveScale = 1.0f; lastAdaptiveChange = 0L; }
    public static synchronized void setSmart(boolean value) { smart = value; save(); }
    public static synchronized boolean smart() { return smart; }
    public static synchronized void frame() {
        long now = System.nanoTime();
        if (lastFrame != 0) {
            FRAME_NS[cursor] = Math.max(1, now - lastFrame);
            cursor = (cursor + 1) % FRAME_NS.length;
            samples = Math.min(samples + 1, FRAME_NS.length);
            if (enabled() && smart && samples >= 30 && now - lastAdaptiveChange > 3_000_000_000L) {
                double avg = averageFrameMs();
                if (avg > targetFrameMs() * 1.20 && adaptiveScale > .35f) { adaptiveScale = Math.max(.35f, adaptiveScale - .15f); lastAdaptiveChange = now; }
                else if (avg < targetFrameMs() * .78 && adaptiveScale < 1f) { adaptiveScale = Math.min(1f, adaptiveScale + .10f); lastAdaptiveChange = now; }
            }
        }
        lastFrame = now;
    }
    private static double targetFrameMs() { return switch (profile) { case ULTRA -> 6.0; case COMPETITIVE -> 8.0; case PERFORMANCE -> 10.0; default -> 16.7; }; }
    public static synchronized double averageFrameMs() { if (samples == 0) return 0; double sum=0; for(int i=0;i<samples;i++) sum += FRAME_NS[i]; return sum / samples / 1_000_000.0; }
    public static synchronized double onePercentLowFps() {
        if (samples < 10) return 0;
        long[] copy = new long[samples]; for(int i=0;i<samples;i++) copy[i]=FRAME_NS[i]; Arrays.sort(copy);
        int idx = Math.min(samples-1, (int)Math.floor((samples-1)*.99));
        return copy[idx] <= 0 ? 0 : 1_000_000_000.0 / copy[idx];
    }
    public static synchronized double currentFps() { double ms=averageFrameMs(); return ms <= 0 ? 0 : 1000.0/ms; }
    public static synchronized double heapUsedMb() { Runtime r=Runtime.getRuntime(); return (r.totalMemory()-r.freeMemory())/1048576.0; }
    public static synchronized double heapMaxMb() { return Runtime.getRuntime().maxMemory()/1048576.0; }
    /** Whether the FPS Boost module is enabled from the main feature list. */
    public static synchronized boolean enabled() { return Config.ON.length > 109 && Config.ON[109]; }

    /** Quality multiplier consumed by Borsh's own decorative renderers/particle emitters. */
    public static synchronized float quality() {
        if (!enabled()) return 1f;
        float base = switch (profile) { case PERFORMANCE -> .72f; case COMPETITIVE -> .50f; case ULTRA -> .25f; default -> 1f; };
        return Math.max(.15f, Math.min(1f, base * adaptiveScale));
    }
    public static synchronized boolean reducedEffects() { return quality() < .80f; }
    public static synchronized int particleBudget(int normal) { return Math.max(1, Math.round(normal * quality())); }
    public static synchronized int geometryBudget(int normal) { return Math.max(6, Math.round(normal * quality())); }
    public static synchronized int entityBudget(int normal) { return Math.max(1, Math.round(normal * quality())); }
    public static synchronized double cosmeticRenderDistance() {
        if (!enabled()) return 64.0;
        return switch (profile) {
            case ULTRA -> 20.0;
            case COMPETITIVE -> 32.0;
            case PERFORMANCE -> 48.0;
            default -> 64.0;
        };
    }
}
