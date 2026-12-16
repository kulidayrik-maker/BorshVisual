package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;

/** User-configured, exact-server auto command. Never runs on singleplayer or on a server not listed in the file. */
public final class AutoCommand {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-autocommands.txt");
    private static final Queue<String> PENDING = new ArrayDeque<>();
    private static String activeServer = "";
    private static int waitTicks;
    private static boolean configHintShown;

    private AutoCommand() {}

    public static void tick(MinecraftClient mc) {
        if (!Config.ON[106]) { activeServer = ""; PENDING.clear(); return; }
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            activeServer = ""; PENDING.clear(); return;
        }
        if (mc.isPaused()) return;
        var entry = mc.getCurrentServerEntry();
        if (entry == null || entry.address == null || entry.address.isBlank()) return;
        String server = entry.address.trim().toLowerCase(Locale.ROOT);
        if (!server.equals(activeServer)) {
            activeServer = server;
            PENDING.clear();
            loadFor(server);
            waitTicks = 30; // allow the server to finish its join sequence before sending user commands
        }
        if (PENDING.isEmpty()) return;
        if (waitTicks-- > 0) return;
        String command = PENDING.poll();
        if (command == null || command.isBlank()) return;
        if (CommandSafe.isBlocked(command)) {
            Hud.notify("Auto Command", "Опасная команда пропущена Command Safe");
        } else {
            mc.getNetworkHandler().sendChatCommand(command);
            Hud.notify("Auto Command", "/" + command + " отправлена для " + server);
        }
        waitTicks = 20;
    }

    private static void loadFor(String server) {
        try {
            if (!Files.exists(FILE)) {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE,
                    "# BorshVisual Auto Command\n" +
                    "# Формат: адрес-сервера|команда-без-слеша\n" +
                    "# Адрес должен точно совпадать с адресом сервера в списке Minecraft.\n" +
                    "# Пример: play.example.net|lobby\n" +
                    "# Можно добавить несколько строк для одного сервера.\n",
                    StandardCharsets.UTF_8);
                if (!configHintShown) { Hud.notify("Auto Command", "Создан файл borshvisual-autocommands.txt в config"); configHintShown = true; }
            }
            List<String> lines = Files.readAllLines(FILE, StandardCharsets.UTF_8);
            for (String line : lines) {
                if (PENDING.size() >= 5) break;
                String clean = line.trim();
                if (clean.isEmpty() || clean.startsWith("#")) continue;
                int sep = clean.indexOf('|');
                if (sep <= 0 || sep == clean.length() - 1) continue;
                String host = clean.substring(0, sep).trim().toLowerCase(Locale.ROOT);
                String cmd = clean.substring(sep + 1).trim();
                if (!(host.equals(server) || host.equals("*"))) continue;
                if (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
                if (cmd.isEmpty() || cmd.length() > 128 || cmd.indexOf('\n') >= 0 || cmd.indexOf('\r') >= 0) continue;
                PENDING.add(cmd);
            }
            if (!PENDING.isEmpty()) Hud.notify("Auto Command", "Подготовлено команд: " + PENDING.size());
        } catch (IOException e) {
            Hud.notify("Auto Command", "Не удалось прочитать файл настроек");
        }
    }
}
