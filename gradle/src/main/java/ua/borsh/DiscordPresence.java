package ua.borsh;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Discord Rich Presence for BorshVisual. Uses the user's own Discord Developer Application ID. */
public final class DiscordPresence {
    private static final long STARTED = System.currentTimeMillis() / 1000L;
    private static volatile boolean running;
    private static volatile String appId = "";
    private static volatile String details = "BorshVisuals";
    private static volatile String state = "В главном меню";
    private static volatile int partySize;
    private static Thread worker;
    private static Ipc ipc;
    private static String lastPayload = "";

    private DiscordPresence() {}

    public static synchronized void start() {
        if (running) return;
        try {
            Path idFile = FabricLoader.getInstance().getConfigDir().resolve("borsh-discord-app.txt");
            if (Files.exists(idFile)) appId = Files.readString(idFile, StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) {}
        if (appId.isBlank() || !appId.matches("[0-9]{10,25}")) return;
        running = true;
        worker = new Thread(DiscordPresence::loop, "BorshVisual-DiscordRPC");
        worker.setDaemon(true);
        worker.start();
    }

    public static void tick(MinecraftClient mc) {
        if (!running || mc == null) return;
        if (mc.player == null || mc.world == null) {
            details = "BorshVisuals"; state = "В лаунчере Minecraft"; partySize = 0;
        } else if (mc.isInSingleplayer()) {
            details = "BorshVisuals в игре"; state = "Одиночный мир"; partySize = 1;
        } else {
            details = "BorshVisuals в игре";
            var entry = mc.getCurrentServerEntry();
            String server = entry == null || entry.address == null || entry.address.isBlank() ? "Сетевая игра" : entry.address;
            int players = 0;
            try { if (mc.getNetworkHandler() != null) players = mc.getNetworkHandler().getPlayerList().size(); } catch (Exception ignored) {}
            state = server + (players > 0 ? " • " + players + " игроков" : "");
            partySize = players;
        }
    }

    private static void loop() {
        while (running) {
            try {
                if (ipc == null && (ipc = Ipc.connect()) != null) {
                    ipc.send(0, "{\"v\":1,\"client_id\":\"" + appId + "\"}");
                    lastPayload = "";
                }
                if (ipc != null) {
                    String payload = activity();
                    if (!payload.equals(lastPayload)) {
                        ipc.send(1, payload);
                        lastPayload = payload;
                    }
                }
                Thread.sleep(ipc == null ? 8000L : 5000L);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
            catch (Exception e) { closeIpc(); try { Thread.sleep(8000L); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); break; } }
        }
        closeIpc();
    }

    private static String activity() {
        String d = escape(limit(details, 120)), s = escape(limit(state, 120));
        String party = partySize > 0 ? ",\"party\":{\"id\":\"borshvisual-party\",\"size\":[" + partySize + "," + partySize + "]}" : "";
        return "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid()
            + ",\"activity\":{\"details\":\"" + d + "\",\"state\":\"" + s
            + "\",\"timestamps\":{\"start\":" + STARTED + "},\"assets\":{\"large_image\":\"borshvisual\",\"large_text\":\"BorshVisual\"},\"instance\":false" + party + "}},\"nonce\":\"" + UUID.randomUUID() + "\"}";
    }

    private static String limit(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 1)) + "…";
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    public static synchronized void stop() { running = false; if (worker != null) worker.interrupt(); closeIpc(); }
    private static synchronized void closeIpc() { if (ipc != null) try { ipc.close(); } catch (Exception ignored) {} ipc = null; }

    private static final class Ipc implements AutoCloseable {
        private final boolean windows; private RandomAccessFile pipe; private SocketChannel socket;
        private Ipc(boolean windows) { this.windows = windows; }
        static Ipc connect() {
            boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
            for (int i = 0; i < 10; i++) {
                Ipc ch = new Ipc(win);
                try {
                    if (win) ch.pipe = new RandomAccessFile("\\\\?\\pipe\\discord-ipc-" + i, "rw");
                    else {
                        Path p = findSocket(i); if (p == null) continue;
                        ch.socket = SocketChannel.open(StandardProtocolFamily.UNIX); ch.socket.connect(UnixDomainSocketAddress.of(p));
                    }
                    return ch;
                } catch (Exception ignored) { ch.close(); }
            }
            return null;
        }
        private static Path findSocket(int i) {
            String[] roots = {System.getenv("XDG_RUNTIME_DIR"), System.getenv("TMPDIR"), System.getenv("TMP"), System.getenv("TEMP"), "/tmp"};
            for (String root : roots) if (root != null && !root.isBlank()) {
                Path p = Path.of(root, "discord-ipc-" + i); if (Files.exists(p)) return p;
                for (String sub : new String[]{"app/com.discordapp.Discord", "snap.discord"}) { p = Path.of(root, sub, "discord-ipc-" + i); if (Files.exists(p)) return p; }
            }
            return null;
        }
        void send(int opcode, String json) throws Exception {
            byte[] data = json.getBytes(StandardCharsets.UTF_8);
            ByteBuffer packet = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
            packet.putInt(opcode).putInt(data.length).put(data).flip();
            if (windows) pipe.write(packet.array()); else while (packet.hasRemaining()) socket.write(packet);
        }
        @Override public void close() { try { if (pipe != null) pipe.close(); } catch (Exception ignored) {} try { if (socket != null) socket.close(); } catch (Exception ignored) {} pipe = null; socket = null; }
    }
}
