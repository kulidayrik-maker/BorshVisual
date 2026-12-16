package ua.borsh;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Config {
    public static final String[] NAMES = {
        "Watermark",
        "Status HUD",
        "Armor HUD",
        "Potions",
        "Keystrokes",
        "Hit Particles",
        "Trails",
        "Jump Circles",
        "China Hat",
        "World Customizer: Sky Color",
        "Atmosphere",
        "Crosshair",
        "Zoom (C)",
        "World Particles: Snow",
        "World Particles: Fireflies",
        "Target HUD",
        "World Customizer: Time",
        "Hand Animations",
        "Coordinates",
        "Notifications",
        "CPS",
        "Timer",
        "Speed",
        "Low HP",
        "Aspect Ratio",
        "Custom Sounds: Click",
        "Custom Sounds: UwU",
        "World Particles: Leaves",
        "Full Bright",
        "Totem Effect",
        "Streamer Mode",
        "Hit Marker",
        "Hit Color",
        "Kill Effect",
        "Render Tweaks",
        "AntiFire",
        "No Hurt Cam",
        "Weather Off",
        "No Pumpkin Overlay",
        "Jump Circles: Burst",
        "Jump Circles: Landing",
        "Orbit Geometry",
        "Soul Trail",
        "Sprint Dust",
        "Footstep Rings",
        "Critical Sparks",
        "Hit Particles: Damage",
        "Low HP Hearts",
        "World Particles: Portal",
        "World Particles: End Stars",
        "World Particles: Nether Ash",
        "World Particles: Water Bubbles",
        "Elytra Trail",
        "Rainbow Trail",
        "Double Jump Circle",
        "Particle Trails",
        "Ambient Glow",
        "Hit Particles: Burst",
        "Crown Halo",
        "Compass HUD",
        "Armor Durability",
        "Cooldowns HUD",
        "FPS Graph",
        "Ping Graph",
        "Crosshair Pro",
        "Block Info",
        "Held Item HUD",
        "Sprint Indicator",
        "Sneak Indicator",
        "Target Distance",
        "3D Halo",
        "3D Orbit Rings",
        "Tracers",
        "Player Boxes",
        "Item Highlighter",
        "Animated Cape",
        "Chat Helper",
        "Graffiti Tags",
        "Item Pickup Logger",
        "Donation Item Logger",
        "Watermark / Top Status Pill",
        "Block Wave",
        "Target ESP",
        "Projectile Prediction",
        "Healing Helper",
        "Hitbox Customizer",
        "Block Overlay",
        "Hotbar Animation",
        "Party Beacon",
        "Inventory HUD",
        "Totem Bar",
        "TNT Timer",
        "Hits",
        "Armor Color",
        "Arrow Nametag",
        "Body Glow",
        "Hit Bubble",
        "Fall Damage",
        "Saturation HUD",
        "Use Progress",
        "Fast Swap",
        "Lock Slot",
        "Mace Helper",
        "PVP Safe",
        "Tab Customizer",
        "Hit Range",
        "Auto Command",
        "Command Safe",
        "Sound Controller", "Optimization", "Weather"};
    public static final String[] SLIDER = {
        null, null, null, null, null, "Количество", "Размер", "Радиус", "Размер", null, "Дальность", "Размер", "Приближение", "Густота", "Количество", "Плавность", "Время суток", "Медленность взмаха", null, null, null, null, null, "Порог здоровья", "Растяжение", "Громкость", "Громкость", "Густота", null, null, null, "Размер", "Интенсивность", "Количество", null, null, null, null, null, "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Ширина", null, "Ширина", null, null, "Длина", null, null, null, null, null, "Радиус", "Радиус", "Дальность", null, null, "Волна ткани", null, "Время жизни", null, null, null, "Размах", "Скорость", null, "Порог голода", "Размер углов", "Расширение", "Скорость", "Высота", null, null, null, null, null, null, null, "Длительность", null, null, null, null, null, null, null, null, "Дальность", null, null, null, null, null};
    public static final boolean[] ON = {
        true, true, true, true, true, true, false, true, false, false, false, true, true, true, true, true, false, false, true, true, true, true, false, true, false, true, false, true, false, true, false, true, true, true, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, true, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, true, false, false, false, false, false, false};
    public static final float[] VAL = new float[NAMES.length];
    public static final int[] COL = new int[NAMES.length];
    public static final int[][] POS = new int[4][2];
    public static final int[] COLORS = {0xE32936, 0xFF4D5A, 0xB71C2C, 0xD81B60, 0x7F111B, 0xFF6972, 0xFF7043};
    public static int theme = 0;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual.properties");
    static { Arrays.fill(VAL, 0.5f); Arrays.fill(COL, -1); }

    public static int color() { return COLORS[theme]; }
    public static int color(int i) { return COL[i] < 0 ? color() : COLORS[COL[i] % COLORS.length]; }
    public static boolean colored(int i) { return i >= 5 && i <= 11 || i == 15 || i >= 31; }

    private static final Path BAK = FILE.resolveSibling("borshvisual.properties.bak");
    private static final Path TMP = FILE.resolveSibling("borshvisual.properties.tmp");

    private static boolean pb(String v, boolean d) {
        if (v == null) return d;
        v = v.trim();
        if (v.equals("true")) return true;
        if (v.equals("false")) return false;
        throw new IllegalArgumentException("bad boolean: " + v);
    }
    private static float pf(String v, float d) {
        if (v == null) return d;
        float f = Float.parseFloat(v.trim());
        if (!Float.isFinite(f)) throw new IllegalArgumentException("bad float: " + v);
        return Math.max(0f, Math.min(1f, f));
    }
    private static int pi(String v, int d) { return v == null ? d : Integer.parseInt(v.trim()); }

    /** Loads the main file; if it is missing keys it keeps defaults, if it is corrupt the .bak is used instead. */
    public static void load() {
        if (!tryLoad(FILE)) tryLoad(BAK);
    }

    /** Strict parse into temporary copies; the live config is only touched when the whole file is valid. */
    private static boolean tryLoad(Path f) {
        if (!Files.exists(f)) return false;
        try (Reader r = Files.newBufferedReader(f)) {
            Properties p = new Properties(); p.load(r);
            boolean[] on = new boolean[ON.length]; float[] val = new float[VAL.length]; int[] col = new int[COL.length];
            int[][] pos = new int[4][2];
            for (int i = 0; i < ON.length; i++) {
                on[i] = pb(p.getProperty("m" + i), ON[i]);
                val[i] = pf(p.getProperty("v" + i), 0.5f);
                col[i] = pi(p.getProperty("c" + i), -1);
            }
            for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) pos[i][k] = pi(p.getProperty("p" + i + k), 0);
            int cfgVersion = pi(p.getProperty("cfgver"), 0);
            if (cfgVersion < 3) on[80] = true; // Move the old left-side FPS/ping readout into the new top-center pill.
            int th = Math.floorMod(pi(p.getProperty("theme"), 0), COLORS.length);
            System.arraycopy(on, 0, ON, 0, on.length);
            System.arraycopy(val, 0, VAL, 0, val.length);
            System.arraycopy(col, 0, COL, 0, col.length);
            for (int i = 0; i < 4; i++) POS[i] = pos[i];
            theme = th;
            return true;
        } catch (IOException | RuntimeException e) { System.err.println("[BorshVisual] config " + f.getFileName() + " unreadable: " + e); return false; }
    }

    /** Atomic save: write temp file, keep a .bak of the previous good config, then swap. */
    public static synchronized void save() {
        Properties p = new Properties();
        for (int i = 0; i < ON.length; i++) {
            p.setProperty("m" + i, "" + ON[i]); p.setProperty("v" + i, "" + VAL[i]); p.setProperty("c" + i, "" + COL[i]);
        }
        for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) p.setProperty("p" + i + k, "" + POS[i][k]);
        p.setProperty("theme", "" + theme);
        p.setProperty("cfgver", "3");
        try {
            try (Writer out = Files.newBufferedWriter(TMP)) { p.store(out, "Borsh Visual"); }
            if (Files.exists(FILE)) Files.copy(FILE, BAK, StandardCopyOption.REPLACE_EXISTING);
            try { Files.move(TMP, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(TMP, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { e.printStackTrace(); }
    }
}
