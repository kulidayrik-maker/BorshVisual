package ua.borsh;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Config {
    public static final String[] NAMES = {"Watermark","FPS и пинг","Броня","Эффекты","Клавиши",
        "Частицы удара","Шлейф","Круг прыжка 3D","China Hat 3D","Цвет неба","Туман","Прицел","Зум (C)","Снег","Светлячки",
        "Target HUD","Своё время","Анимация рук","Координаты","Уведомления","CPS","Таймер и часы","Скорость","Мало HP","Растяг","Звук Click","Звук UwU","Листопад","Full Bright","Тотемы","Стример","Hit Marker","Damage Flash","Kill Effects","Smooth Mode","AntiFire","No Hurt Cam","Weather Off","No Pumpkin Overlay","Jump Geometry Burst","Landing Burst 3D","Orbit Geometry","Soul Trail","Sprint Dust","Footstep Rings","Critical Sparks","Damage Particles","Low HP Hearts","Portal Particles","End Stars","Nether Ash","Water Bubbles","Elytra Trail","Rainbow Trail","Double Jump Ring 3D","Particle Trails","Ambient Glow","Hit Burst","Crown Halo 3D",
        "Компас HUD","Прочность брони","Attack Cooldown","FPS Graph","Ping Graph","Crosshair Pro",
        "Block Info","Held Item HUD","Sprint Indicator","Sneak Indicator","Target Distance",
        "3D Halo","3D Orbit Rings","Player Tracers 3D","Player Boxes 3D","Dropped Item Markers",
        "Animated Cape 3D","Phrase Notifications","Graffiti Tags",
        "Item Pickup Logger","Только донат-предметы (логгер)","Dynamic Island","Block Wave (круг прыжка)",
        "Target ESP (Orbit)","Predictions (жемчуг/снаряды)","Auto Eat",
        "Hitbox Corners","Block Overlay","Hotbar Animation","Party Beacon","Inventory HUD (Pulse-style)","Totem Bar HUD","TNT Timer HUD","Hit Counter HUD"};
    public static final String[] SLIDER = {null, null, null, null, null, "Количество", "Размер", "Радиус", "Размер", null, "Дальность", "Размер", "Приближение", "Густота", "Количество", "Плавность", "Время суток", "Медленность взмаха", null, null, null, null, null, "Порог здоровья", "Растяжение", "Громкость", "Громкость", "Густота", null, null, null, "Размер", "Интенсивность", "Количество", null, null, null, null, null, "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Ширина", null, "Ширина", null, null, "Длина", null, null, null, null, null, "Радиус", "Радиус", "Дальность", null, null, "Волна ткани", null, "Время жизни", null, null, null, "Размах", "Скорость", null, "Порог голода", "Размер углов", "Расширение", "Скорость", "Высота",null,null,null,null};
    public static final boolean[] ON = {true, true, true, true, true, true, false, true, false, false, false, true, true, true, true, true, false, false, true, true, true, true, false, true, false, true, false, true, false, true, false, true, true, true, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false,
        false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false};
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
        p.setProperty("cfgver", "2");
        try {
            try (Writer out = Files.newBufferedWriter(TMP)) { p.store(out, "Borsh Visual"); }
            if (Files.exists(FILE)) Files.copy(FILE, BAK, StandardCopyOption.REPLACE_EXISTING);
            try { Files.move(TMP, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(TMP, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { e.printStackTrace(); }
    }
}
