package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GraphicsMode;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.client.option.GameOptions;

import java.nio.file.*;
import java.io.*;
import java.util.*;

/**
 * Client-only performance profiles. The module snapshots the user's local video
 * options once, applies a reversible preset while enabled, and restores the exact
 * snapshot when disabled. It never changes server-side simulation settings.
 */
public final class PerformanceOptimizer {
    public enum Profile { BALANCED, PERFORMANCE, COMPETITIVE, ULTRA, EXTREME, CUSTOM }
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-performance.properties");
    private static final long[] FRAME_NS = new long[3600]; // up to 60 s at 60 FPS
    private static int cursor, samples;
    private static long lastFrame;
    // Statistics are refreshed at 2 Hz, not sorted/allocated on every rendered frame.
    private static long lastStatsRefresh;
    private static double cachedAverageFrameMs;
    private static double cachedOnePercentLowFps;
    private static Profile profile = Profile.BALANCED;
    private static boolean smart = false;
    private static float adaptiveScale = 1.0f;
    private static long lastAdaptiveChange;
    private static OptionSnapshot optionSnapshot;
    private static Profile lastAppliedProfile;
    private static boolean optionsWereApplied;
    // Do not touch Minecraft/Sodium video options during title-screen, login, or
    // the first moments after a world is created. Some renderers rebuild pipelines
    // when distance/graphics options change; doing that during JOIN can crash.
    private static net.minecraft.client.world.ClientWorld stableWorld;
    private static int stableWorldTicks;

    private record OptionSnapshot(GraphicsMode graphics, CloudRenderMode clouds, ParticlesMode particles,
                                  boolean ambientOcclusion, boolean entityShadows, boolean vsync,
                                  int viewDistance, double entityDistance, int biomeBlend, int maxFps) {
        static OptionSnapshot capture(GameOptions options) {
            return new OptionSnapshot(
                options.getGraphicsMode().getValue(), options.getCloudRenderMode().getValue(),
                options.getParticles().getValue(), options.getAo().getValue(),
                options.getEntityShadows().getValue(), options.getEnableVsync().getValue(),
                options.getViewDistance().getValue(), options.getEntityDistanceScaling().getValue(),
                options.getBiomeBlendRadius().getValue(), options.getMaxFps().getValue());
        }
        void apply(GameOptions options) {
            options.getGraphicsMode().setValue(graphics);
            options.getCloudRenderMode().setValue(clouds);
            options.getParticles().setValue(particles);
            options.getAo().setValue(ambientOcclusion);
            options.getEntityShadows().setValue(entityShadows);
            options.getEnableVsync().setValue(vsync);
            options.getViewDistance().setValue(viewDistance);
            options.getEntityDistanceScaling().setValue(entityDistance);
            options.getBiomeBlendRadius().setValue(biomeBlend);
            options.getMaxFps().setValue(maxFps);
        }
        void write(Properties p) {
            p.setProperty("snapshot.graphics", graphics.name());
            p.setProperty("snapshot.clouds", clouds.name());
            p.setProperty("snapshot.particles", particles.name());
            p.setProperty("snapshot.ao", Boolean.toString(ambientOcclusion));
            p.setProperty("snapshot.shadows", Boolean.toString(entityShadows));
            p.setProperty("snapshot.vsync", Boolean.toString(vsync));
            p.setProperty("snapshot.viewDistance", Integer.toString(viewDistance));
            p.setProperty("snapshot.entityDistance", Double.toString(entityDistance));
            p.setProperty("snapshot.biomeBlend", Integer.toString(biomeBlend));
            p.setProperty("snapshot.maxFps", Integer.toString(maxFps));
        }
        static OptionSnapshot read(Properties p) {
            try {
                return new OptionSnapshot(
                    GraphicsMode.valueOf(p.getProperty("snapshot.graphics")),
                    CloudRenderMode.valueOf(p.getProperty("snapshot.clouds")),
                    ParticlesMode.valueOf(p.getProperty("snapshot.particles")),
                    Boolean.parseBoolean(p.getProperty("snapshot.ao")),
                    Boolean.parseBoolean(p.getProperty("snapshot.shadows")),
                    Boolean.parseBoolean(p.getProperty("snapshot.vsync")),
                    Integer.parseInt(p.getProperty("snapshot.viewDistance")),
                    Double.parseDouble(p.getProperty("snapshot.entityDistance")),
                    Integer.parseInt(p.getProperty("snapshot.biomeBlend")),
                    Integer.parseInt(p.getProperty("snapshot.maxFps")));
            } catch (RuntimeException ex) { return null; }
        }
    }

    private PerformanceOptimizer() {}

    public static synchronized void load() {
        if (!Files.isRegularFile(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
            String storedSchema = p.getProperty("schema", "1");
            try { profile = Profile.valueOf(p.getProperty("profile", "BALANCED")); }
            catch (IllegalArgumentException ignored) { profile = Profile.BALANCED; }
            // v25.11 could silently escalate PERFORMANCE to EXTREME. Reset only
            // pre-v25.12 profile choice once; the user can explicitly reselect EXTREME.
            if (!"3".equals(storedSchema)) profile = Profile.BALANCED;
            smart = Boolean.parseBoolean(p.getProperty("smart", "false"));
            if (Boolean.parseBoolean(p.getProperty("snapshot.captured", "false"))) {
                optionSnapshot = OptionSnapshot.read(p);
                if (optionSnapshot == null) System.err.println("[BorshVisual] Invalid FPS options snapshot; it will be recaptured safely.");
            }
            if (!"3".equals(storedSchema)) save();
        } catch (IOException e) { System.err.println("[BorshVisual] Performance config read failed: " + e); }
    }

    public static synchronized void save() {
        Properties p = new Properties();
        p.setProperty("schema", "3");
        p.setProperty("profile", profile.name());
        p.setProperty("smart", Boolean.toString(smart));
        p.setProperty("snapshot.captured", Boolean.toString(optionSnapshot != null));
        if (optionSnapshot != null) optionSnapshot.write(p);
        Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, "BorshVisual Performance - reversible local options"); }
            try { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { System.err.println("[BorshVisual] Performance config save failed: " + e); }
    }

    public static synchronized void setProfile(Profile value) {
        profile = value == null ? Profile.BALANCED : value;
        adaptiveScale = 1f;
        lastAppliedProfile = null;
        save();
    }
    public static synchronized Profile profile() { return profile; }
    public static synchronized void resetAdaptiveQuality() { adaptiveScale = 1.0f; lastAdaptiveChange = 0L; }
    public static synchronized void setSmart(boolean value) { smart = value; save(); }
    public static synchronized boolean smart() { return smart; }

    /**
     * Apply reversible local video settings only after the joined world is stable.
     * Restoring settings is always allowed immediately, including while disconnecting.
     */
    public static synchronized void syncGameOptions(MinecraftClient mc) {
        if (mc == null || mc.options == null) return;
        GameOptions options = mc.options;
        if (!enabled()) {
            stableWorld = null;
            stableWorldTicks = 0;
            if (optionSnapshot != null) {
                try {
                    optionSnapshot.apply(options);
                    options.write();
                } catch (RuntimeException ex) {
                    System.err.println("[BorshVisual] Could not restore video options: " + ex);
                }
                optionSnapshot = null;
                lastAppliedProfile = null;
                optionsWereApplied = false;
                save();
            }
            return;
        }

        // Migration recovery: if a prior build left EXTREME settings active, restore
        // the saved original options on the title screen before the next server join.
        if (profile == Profile.BALANCED && optionSnapshot != null && mc.player == null && mc.world == null) {
            try {
                optionSnapshot.apply(options);
                options.write();
                optionSnapshot = null;
                optionsWereApplied = false;
                lastAppliedProfile = null;
                save();
            } catch (RuntimeException ex) {
                System.err.println("[BorshVisual] Could not restore migrated FPS settings on title screen: " + ex);
            }
            return;
        }

        // Wait until the actual server world/player/network handler exist and have
        // remained stable for 60 client ticks (~3 seconds). This avoids option
        // callbacks while the client is switching from login screen to world.
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            stableWorld = null;
            stableWorldTicks = 0;
            return;
        }
        if (stableWorld != mc.world) {
            stableWorld = mc.world;
            stableWorldTicks = 0;
            return;
        }
        if (stableWorldTicks < 60) {
            stableWorldTicks++;
            return;
        }

        if (lastAppliedProfile == profile && optionsWereApplied) return;
        try {
            if (optionSnapshot == null) {
                optionSnapshot = OptionSnapshot.capture(options);
                save();
            }
            if (profile == Profile.BALANCED || profile == Profile.CUSTOM) {
                optionSnapshot.apply(options);
            } else {
                applyProfile(options, optionSnapshot, profile);
            }
            options.write();
            lastAppliedProfile = profile;
            optionsWereApplied = true;
        } catch (RuntimeException ex) {
            // If Sodium/another renderer rejects a setting, roll back and turn the
            // module off instead of taking down the entire Minecraft client.
            try {
                if (optionSnapshot != null) {
                    optionSnapshot.apply(options);
                    options.write();
                }
            } catch (RuntimeException restoreError) {
                System.err.println("[BorshVisual] Video-option rollback also failed: " + restoreError);
            }
            optionSnapshot = null;
            lastAppliedProfile = null;
            optionsWereApplied = false;
            Config.ON[109] = false;
            Config.save();
            save();
            System.err.println("[BorshVisual] FPS Boost disabled after video-option error: " + ex);
        }
    }

    private static void applyProfile(GameOptions options, OptionSnapshot original, Profile selected) {
        options.getGraphicsMode().setValue(GraphicsMode.FAST);
        options.getCloudRenderMode().setValue(CloudRenderMode.OFF);
        options.getParticles().setValue(selected == Profile.PERFORMANCE ? ParticlesMode.DECREASED : ParticlesMode.MINIMAL);
        options.getAo().setValue(false);
        options.getEntityShadows().setValue(false);
        options.getEnableVsync().setValue(false);
        options.getMaxFps().setValue(260); // Minecraft's highest/unlimited cap value.
        options.getBiomeBlendRadius().setValue(0);
        int distance = switch (selected) {
            case PERFORMANCE -> 12;
            case COMPETITIVE -> 10;
            case ULTRA -> 8;
            case EXTREME -> 6;
            default -> original.viewDistance();
        };
        double entityDistance = switch (selected) {
            case PERFORMANCE -> .85;
            case COMPETITIVE -> .70;
            case ULTRA -> .50;
            // Minecraft's Entity Distance slider has a 0.5 lower bound.
            case EXTREME -> .50;
            default -> original.entityDistance();
        };
        options.getViewDistance().setValue(Math.max(2, Math.min(original.viewDistance(), distance)));
        options.getEntityDistanceScaling().setValue(Math.max(.5, Math.min(original.entityDistance(), entityDistance)));
    }

    public static synchronized void frame() {
        long now = System.nanoTime();
        if (lastFrame != 0) {
            FRAME_NS[cursor] = Math.max(1, now - lastFrame);
            cursor = (cursor + 1) % FRAME_NS.length;
            samples = Math.min(samples + 1, FRAME_NS.length);
            refreshStats(now);
            if (enabled() && smart && samples >= 30 && now - lastAdaptiveChange > 3_000_000_000L) {
                double avg = cachedAverageFrameMs;
                if (avg > targetFrameMs() * 1.20 && adaptiveScale > .20f) { adaptiveScale = Math.max(.20f, adaptiveScale - .15f); lastAdaptiveChange = now; }
                else if (avg < targetFrameMs() * .78 && adaptiveScale < 1f) { adaptiveScale = Math.min(1f, adaptiveScale + .10f); lastAdaptiveChange = now; }
            }
        }
        lastFrame = now;
    }

    private static double targetFrameMs() {
        return switch (profile) {
            case EXTREME -> 5.5;
            case ULTRA -> 6.0;
            case COMPETITIVE -> 8.0;
            case PERFORMANCE -> 10.0;
            default -> 16.7;
        };
    }
    private static void refreshStats(long now) {
        if (samples == 0) {
            cachedAverageFrameMs = 0;
            cachedOnePercentLowFps = 0;
            lastStatsRefresh = now;
            return;
        }
        if (lastStatsRefresh != 0 && now - lastStatsRefresh < 500_000_000L) return;
        double sum = 0;
        for (int i = 0; i < samples; i++) sum += FRAME_NS[i];
        cachedAverageFrameMs = sum / samples / 1_000_000.0;
        if (samples < 10) cachedOnePercentLowFps = 0;
        else {
            long[] copy = Arrays.copyOf(FRAME_NS, samples);
            Arrays.sort(copy);
            int idx = Math.min(samples - 1, (int) Math.floor((samples - 1) * .99));
            cachedOnePercentLowFps = copy[idx] <= 0 ? 0 : 1_000_000_000.0 / copy[idx];
        }
        lastStatsRefresh = now;
    }

    public static synchronized double averageFrameMs() { return cachedAverageFrameMs; }
    public static synchronized double onePercentLowFps() { return cachedOnePercentLowFps; }
    public static synchronized double currentFps() {
        double ms = cachedAverageFrameMs;
        return ms <= 0 ? 0 : 1000.0 / ms;
    }
    public static synchronized double heapUsedMb() { Runtime r=Runtime.getRuntime(); return (r.totalMemory()-r.freeMemory())/1048576.0; }
    public static synchronized double heapMaxMb() { return Runtime.getRuntime().maxMemory()/1048576.0; }
    /** Whether the FPS Boost module is enabled from the main feature list. */
    public static synchronized boolean enabled() { return Config.ON.length > 109 && Config.ON[109]; }
    public static synchronized boolean extreme() { return enabled() && profile == Profile.EXTREME; }

    /** Decorative world effects are omitted in the max-FPS preset; gameplay modules remain active. */
    public static synchronized boolean allowDecorativeEffects() { return !extreme(); }

    /** The top status/media island remains visible; secondary Borsh HUD overlays are skipped in EXTREME. */
    public static synchronized boolean allowExtraHud() { return !extreme(); }

    /**
     * Particle creation is disabled for Borsh-owned effects only in EXTREME.
     * Vanilla particles are controlled separately by the reversible Minecraft option snapshot.
     */
    public static synchronized boolean allowBorshParticles() { return !extreme(); }

    /** Quality multiplier consumed by Borsh's own decorative renderers/particle emitters. */
    public static synchronized float quality() {
        if (!enabled()) return 1f;
        float base = switch (profile) {
            case PERFORMANCE -> .72f;
            case COMPETITIVE -> .50f;
            case ULTRA -> .25f;
            case EXTREME -> .08f;
            default -> 1f;
        };
        return Math.max(.035f, Math.min(1f, base * adaptiveScale));
    }
    public static synchronized boolean reducedEffects() { return quality() < .80f; }
    public static synchronized int particleBudget(int normal) {
        if (normal <= 0) return 0;
        float q = quality();
        if (q < .10f) return 0;
        return Math.max(1, Math.round(normal * q));
    }
    public static synchronized int geometryBudget(int normal) { return Math.max(extreme() ? 4 : 6, Math.round(normal * quality())); }
    public static synchronized int entityBudget(int normal) { return Math.max(1, Math.round(normal * quality())); }
    public static synchronized int predictionSteps(int normal) {
        if (!enabled()) return normal;
        return switch (profile) {
            case EXTREME -> Math.min(normal, 28);
            case ULTRA -> Math.min(normal, 44);
            case COMPETITIVE -> Math.min(normal, 64);
            case PERFORMANCE -> Math.min(normal, 84);
            default -> normal;
        };
    }
    public static synchronized double cosmeticRenderDistance() {
        if (!enabled()) return 64.0;
        return switch (profile) {
            case EXTREME -> 12.0;
            case ULTRA -> 20.0;
            case COMPETITIVE -> 32.0;
            case PERFORMANCE -> 48.0;
            default -> 64.0;
        };
    }
}
