package ua.borsh;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Список друзей: config/borshfriends.txt, по нику на строку. Регистр ников не важен. */
public class Friends {
    public static final Pattern NICK = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshfriends.txt");
    private static final Map<String, String> LIST = new LinkedHashMap<>();   // ник в нижнем регистре -> как написал игрок

    public static void load() {
        LIST.clear();
        if (!Files.exists(FILE)) return;
        try {
            for (String line : Files.readAllLines(FILE)) {
                String n = line.trim();
                if (NICK.matcher(n).matches()) LIST.put(n.toLowerCase(Locale.ROOT), n);
            }
        } catch (IOException e) { e.printStackTrace(); }
    }

    private static void save() {
        try { Files.write(FILE, new ArrayList<>(LIST.values())); }
        catch (IOException e) { e.printStackTrace(); }
    }

    public static boolean has(String name) { return name != null && LIST.containsKey(name.toLowerCase(Locale.ROOT)); }

    public static boolean add(String name) {
        if (!NICK.matcher(name).matches() || has(name)) return false;
        LIST.put(name.toLowerCase(Locale.ROOT), name);
        save();
        return true;
    }

    public static void remove(String name) {
        if (LIST.remove(name.toLowerCase(Locale.ROOT)) != null) save();
    }

    public static List<String> names() { return new ArrayList<>(LIST.values()); }
}
