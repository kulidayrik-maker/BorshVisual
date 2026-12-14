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
        "Animated Cape 3D","Phrase Notifications","Graffiti Tags"};
    public static final String[] SLIDER = {null, null, null, null, null, "Количество", "Размер", "Радиус", "Размер", null, "Дальность", "Размер", "Приближение", "Густота", "Количество", "Плавность", "Время суток", "Медленность взмаха", null, null, null, null, null, "Порог здоровья", "Растяжение", "Громкость", "Громкость", "Густота", null, null, null, "Размер", "Интенсивность", "Количество", null, null, null, null, null, "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Количество", "Ширина", null, "Ширина", null, null, "Длина", null, null, null, null, null, "Радиус", "Радиус", "Дальность", null, null, "Волна ткани", null, "Время жизни"};
    public static final boolean[] ON = {true, true, true, true, true, true, false, true, false, false, false, true, true, true, true, true, false, false, true, true, true, true, false, true, false, true, false, true, false, true, false, true, true, true, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false,
        false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, false};
    public static final float[] VAL = new float[NAMES.length];
    public static final int[] COL = new int[NAMES.length];
    public static final int[][] POS = new int[4][2];
    public static final int[] COLORS = {0xE32936, 0xFFFFFF, 0xB71C2C, 0xF5F5F5, 0x7F111B, 0xFF6972, 0xE8E4E4};
    public static int theme = 0;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual.properties");
    static { Arrays.fill(VAL, 0.5f); Arrays.fill(COL, -1); }

    public static int color() { return COLORS[theme]; }
    public static int color(int i) { return COL[i] < 0 ? color() : COLORS[COL[i] % COLORS.length]; }
    public static boolean colored(int i) { return i >= 5 && i <= 11 || i == 15 || i >= 31; }

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (Reader r = Files.newBufferedReader(FILE)) {
            Properties p = new Properties(); p.load(r);
            for (int i = 0; i < ON.length; i++) {
                ON[i] = Boolean.parseBoolean(p.getProperty("m" + i, "" + ON[i]));
                VAL[i] = Float.parseFloat(p.getProperty("v" + i, "0.5"));
                COL[i] = Integer.parseInt(p.getProperty("c" + i, "-1"));
            }
            for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++)
                POS[i][k] = Integer.parseInt(p.getProperty("p" + i + k, "0"));
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), COLORS.length);
        } catch (IOException | NumberFormatException e) { e.printStackTrace(); }
    }

    public static void save() {
        Properties p = new Properties();
        for (int i = 0; i < ON.length; i++) {
            p.setProperty("m" + i, "" + ON[i]); p.setProperty("v" + i, "" + VAL[i]); p.setProperty("c" + i, "" + COL[i]);
        }
        for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) p.setProperty("p" + i + k, "" + POS[i][k]);
        p.setProperty("theme", "" + theme);
        try (Writer out = Files.newBufferedWriter(FILE)) { p.store(out, "Borsh Visual"); }
        catch (IOException e) { e.printStackTrace(); }
    }
}
