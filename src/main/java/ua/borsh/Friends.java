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
    private static long fileModified = Long.MIN_VALUE;
    private static long fileSize = Long.MIN_VALUE;

    public static synchronized void load() {
        LIST.clear();
        try {
            if (Files.exists(FILE)) {
                for (String line : Files.readAllLines(FILE)) {
                    String n = line.trim();
                    if (NICK.matcher(n).matches()) LIST.put(n.toLowerCase(Locale.ROOT), n);
                }
            }
            rememberFileState();
        } catch (IOException e) { e.printStackTrace(); }
    }

    /** Перечитывает список, если его изменил лаунчер или другой экземпляр клиента. */
    public static synchronized void reloadIfChanged() {
        try {
            long modified = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1L;
            long size = Files.exists(FILE) ? Files.size(FILE) : -1L;
            if (modified != fileModified || size != fileSize) load();
        } catch (IOException e) { e.printStackTrace(); }
    }

    private static void rememberFileState() throws IOException {
        fileModified = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1L;
        fileSize = Files.exists(FILE) ? Files.size(FILE) : -1L;
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.write(FILE, new ArrayList<>(LIST.values()));
            rememberFileState();
        } catch (IOException e) { e.printStackTrace(); }
    }

    public static synchronized boolean has(String name) { return name != null && LIST.containsKey(name.toLowerCase(Locale.ROOT)); }

    public static synchronized boolean add(String name) {
        if (!NICK.matcher(name).matches() || has(name)) return false;
        LIST.put(name.toLowerCase(Locale.ROOT), name);
        save();
        Emotes.friendsChanged();
        return true;
    }

    public static synchronized void remove(String name) {
        if (LIST.remove(name.toLowerCase(Locale.ROOT)) != null) {
            save();
            Emotes.friendsChanged();
        }
    }

    /** Replace the local cache with the authoritative account-server friend list. */
    public static synchronized void replace(Collection<String> names) {
        Map<String, String> next = new LinkedHashMap<>();
        if (names != null) for (String value : names) {
            String n = value == null ? "" : value.trim();
            if (NICK.matcher(n).matches()) next.putIfAbsent(n.toLowerCase(Locale.ROOT), n);
        }
        if (!LIST.equals(next)) {
            LIST.clear(); LIST.putAll(next); save(); Emotes.friendsChanged();
        }
    }

    public static synchronized List<String> names() { return new ArrayList<>(LIST.values()); }
}
