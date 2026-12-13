package ua.borsh;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class Config {
    public static final String[] NAMES = {"Watermark","FPS и пинг","Броня","Эффекты","Клавиши",
        "Частицы удара","Шлейф","Круг прыжка","China Hat","Цвет неба","Цвет тумана","Прицел","Зум (C)","Снег","Светлячки","Target HUD"};
    public static final boolean[] ON = {true,true,true,true,true,true,false,true,false,false,false,true,true,true,true,true};
    public static final int[] COLORS = {0xC2185B, 0x5FBF4A, 0x4FC3F7, 0xB388FF, 0xFFB74D};
    public static int theme = 0;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual.properties");

    public static int color() { return COLORS[theme]; }

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (Reader r = Files.newBufferedReader(FILE)) {
            Properties p = new Properties(); p.load(r);
            for (int i = 0; i < ON.length; i++) ON[i] = Boolean.parseBoolean(p.getProperty("m" + i, "" + ON[i]));
            theme = Math.floorMod(Integer.parseInt(p.getProperty("theme", "0")), COLORS.length);
        } catch (IOException | NumberFormatException e) { e.printStackTrace(); }
    }

    public static void save() {
        Properties p = new Properties();
        for (int i = 0; i < ON.length; i++) p.setProperty("m" + i, "" + ON[i]);
        p.setProperty("theme", "" + theme);
        try (Writer w = Files.newBufferedWriter(FILE)) { p.store(w, "Borsh Visual"); }
        catch (IOException e) { e.printStackTrace(); }
    }
}
