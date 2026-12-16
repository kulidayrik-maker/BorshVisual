package ua.borsh;

import java.util.Set;
import java.util.Locale;

/** Blocks only high-impact server administration commands when the user enables Command Safe. */
public final class CommandSafe {
    private static final Set<String> BLOCKED = Set.of(
        "op", "deop", "ban", "ban-ip", "pardon", "pardon-ip", "kick", "whitelist",
        "stop", "restart", "reload", "save-all", "debug", "jfr"
    );
    private CommandSafe() {}

    public static boolean isBlocked(String command) {
        if (command == null || command.isBlank()) return false;
        String clean = command.stripLeading();
        while (clean.startsWith("/")) clean = clean.substring(1).stripLeading();
        if (clean.isEmpty()) return false;
        String root = clean.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        int namespace = root.indexOf(':');
        if (namespace >= 0 && namespace + 1 < root.length()) root = root.substring(namespace + 1);
        return Config.ON[107] && BLOCKED.contains(root);
    }

    public static boolean allow(String command) {
        if (!isBlocked(command)) return true;
        String root = command.stripLeading().replaceFirst("^/+", "").split("\\s+", 2)[0];
        Hud.notify("Command Safe", "Команда /" + root + " остановлена. Выключи защиту, если уверен.");
        return false;
    }
}
