package ua.borsh;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compact media/lyrics capsule fed by Windows' current media-session metadata. */
public final class MediaHud {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir();
    private static final Path STATUS = CONFIG.resolve("borshvisual-media.json");
    private static final Path LYRICS = CONFIG.resolve("borshvisual-lyrics.lrc");
    private static final Path LYRIC_META = CONFIG.resolve("borshvisual-lyrics.json");
    private static final Path COVER = CONFIG.resolve("borshvisual-media-cover.png");
    private static final Identifier COVER_ID = Identifier.of("borshvisual", "media_cover");
    private static final Pattern LRC = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.](\\d{1,3}))?]\\s*(.*)");
    private static final List<Lyric> LINES = new ArrayList<>();
    private static long lastRead, statusMtime = -1, lyricMtime = -1, lyricMetaMtime = -1, coverMtime = -1;
    private static String title = "", artist = "", source = "", lastTrackKey = "";
    private static String lyricTrack = "", lyricArtist = "";
    private static double positionSeconds, durationSeconds;
    private static boolean playing;
    private static NativeImageBackedTexture coverTexture;
    private static boolean coverRegistered;

    private record Lyric(double time, String text) {}
    private MediaHud() {}

    public static void render(DrawContext context, MinecraftClient mc, int width) {
        if (mc.player == null || mc.options.hudHidden) return;
        refresh(mc);
        if (!playing || title.isBlank()) return;
        int w = Math.min(330, Math.max(240, width - 24));
        int x = (width - w) / 2, y = 33, h = 34;
        Draw.round(context, x, y, w, h, 10, 0xE90A080B);
        Draw.round(context, x + 1, y + 1, w - 2, h - 2, 9, 0xB719151B);
        int art = x + 6;
        Draw.round(context, art, y + 5, 24, 24, 5, 0xFF34252D);
        if (coverRegistered) {
            try { context.drawTexture(RenderLayer::getGuiTextured, COVER_ID, art, y + 5, 0f, 0f, 24, 24, 24, 24); }
            catch (RuntimeException ignored) { }
        } else {
            context.drawTextWithShadow(mc.textRenderer, "♫", art + 8, y + 12, 0xFFFF9DA3);
        }
        int textX = x + 37, textRight = x + w - 9;
        String heading = title + (artist.isBlank() ? "" : "  ·  " + artist);
        String lyric = currentLyric();
        if (lyric.isBlank()) lyric = source.isBlank() ? "Сейчас воспроизводится" : source;
        context.enableScissor(textX, y + 3, textRight, y + 16);
        int textWidth = mc.textRenderer.getWidth(heading);
        int maxScroll = Math.max(0, textWidth - (textRight - textX));
        int scroll = maxScroll == 0 ? 0 : (int)((System.currentTimeMillis() / 42L) % (maxScroll + 70L)) - 35;
        context.drawTextWithShadow(mc.textRenderer, heading, textX - Math.max(0, scroll), y + 5, 0xFFF4EFF8);
        context.disableScissor();
        context.enableScissor(textX, y + 18, textRight, y + 31);
        context.drawTextWithShadow(mc.textRenderer, mc.textRenderer.trimToWidth(lyric, textRight - textX), textX, y + 20,
            LINES.isEmpty() ? 0xFF9C929F : 0xFFFFB8BE);
        context.disableScissor();
    }

    private static void refresh(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (now - lastRead < 500) return;
        lastRead = now;
        try {
            if (Files.exists(STATUS)) {
                long mtime = Files.getLastModifiedTime(STATUS).toMillis();
                // The monitor updates position frequently; read it at a bounded 2 Hz.
                if (mtime != statusMtime) {
                    JsonObject j = JsonParser.parseString(Files.readString(STATUS, StandardCharsets.UTF_8)).getAsJsonObject();
                    title = get(j, "title"); artist = get(j, "artist"); source = get(j, "source");
                    playing = j.has("playing") && j.get("playing").getAsBoolean();
                    positionSeconds = number(j, "position_seconds"); durationSeconds = number(j, "duration_seconds");
                    statusMtime = mtime;
                }
            } else { playing = false; title = ""; }
        } catch (Exception ignored) { playing = false; }
        try {
            long metaMtime = Files.exists(LYRIC_META) ? Files.getLastModifiedTime(LYRIC_META).toMillis() : -1;
            long lrcMtime = Files.exists(LYRICS) ? Files.getLastModifiedTime(LYRICS).toMillis() : -1;
            boolean lyricFilesChanged = metaMtime != lyricMetaMtime || lrcMtime != lyricMtime;
            if (lyricFilesChanged) {
                LINES.clear(); lyricMetaMtime = metaMtime; lyricMtime = lrcMtime;
                lyricTrack = ""; lyricArtist = "";
                if (metaMtime >= 0 && lrcMtime >= 0) {
                    JsonObject meta = JsonParser.parseString(Files.readString(LYRIC_META, StandardCharsets.UTF_8)).getAsJsonObject();
                    lyricTrack = get(meta, "track"); lyricArtist = get(meta, "artist");
                    if (sameTrack(title, lyricTrack) && (artist.isBlank() || lyricArtist.isBlank() || sameTrack(artist, lyricArtist))) {
                        for (String line : Files.readAllLines(LYRICS, StandardCharsets.UTF_8)) {
                            Matcher m = LRC.matcher(line.trim());
                            if (!m.matches()) continue;
                            double seconds = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
                            if (m.group(3) != null) seconds += Integer.parseInt((m.group(3) + "00").substring(0, 2)) / 100.0;
                            String text = m.group(4).trim();
                            if (!text.isEmpty()) LINES.add(new Lyric(seconds, text));
                        }
                        LINES.sort(Comparator.comparingDouble(Lyric::time));
                    }
                }
            }
            // A track change immediately hides lyrics not explicitly matched to the new title/artist.
            if (!sameTrack(title, lyricTrack) || (!artist.isBlank() && !lyricArtist.isBlank() && !sameTrack(artist, lyricArtist))) LINES.clear();
        } catch (Exception ignored) { LINES.clear(); }
        try {
            long mtime = Files.exists(COVER) ? Files.getLastModifiedTime(COVER).toMillis() : -1;
            if (mtime != coverMtime) {
                coverMtime = mtime;
                coverRegistered = false;
                if (mtime >= 0) try (InputStream input = Files.newInputStream(COVER)) {
                    NativeImage image = NativeImage.read(input);
                    if (image != null) {
                        NativeImageBackedTexture next = new NativeImageBackedTexture(image);
                        mc.execute(() -> {
                            try {
                                mc.getTextureManager().registerTexture(COVER_ID, next);
                                coverTexture = next;
                                coverRegistered = true;
                            } catch (RuntimeException ex) {
                                next.close();
                                coverRegistered = false;
                            }
                        });
                    }
                }
            }
        } catch (Exception ignored) { coverRegistered = false; }
        String key = title + "|" + artist;
        if (!key.equals(lastTrackKey)) { lastTrackKey = key; }
    }

    private static String currentLyric() {
        if (LINES.isEmpty()) return "";
        double t = Math.max(0, positionSeconds);
        String active = "";
        for (Lyric line : LINES) {
            if (line.time() > t) break;
            active = line.text();
        }
        return active;
    }

    private static boolean sameTrack(String a, String b) {
        String target = normalize(b);
        if (target.isEmpty()) return false;
        String cleaned = cleanTitle(a);
        if (normalize(cleaned).equals(target)) return true;
        for (String part : cleaned.split("\\s+[|·–—-]\\s+")) {
            if (normalize(part).equals(target)) return true;
        }
        return false;
    }
    private static String cleanTitle(String value) {
        if (value == null) return "";
        return value.replaceAll("(?i)\\s*[\\[(](?:official\\s+)?(?:music\\s+)?(?:video|audio|lyrics?|visuali[sz]er)[^\\])]*[\\])]", " ")
            .replaceAll("(?i)\\s*[|·–—-]\\s*(?:official\\s+)?(?:music\\s+)?(?:video|audio|lyrics?|visuali[sz]er)\\b.*$", " ")
            .replaceAll("\\s+", " ").trim();
    }
    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
    private static String get(JsonObject j, String key) {
        return j.has(key) && !j.get(key).isJsonNull() ? j.get(key).getAsString() : "";
    }
    private static double number(JsonObject j, String key) {
        try { return j.has(key) ? j.get(key).getAsDouble() : 0; } catch (RuntimeException ignored) { return 0; }
    }
}
