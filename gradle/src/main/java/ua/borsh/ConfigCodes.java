package ua.borsh;
import net.fabricmc.loader.api.FabricLoader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Конфиги как коды: «BVC1.…» можно скопировать, отправить другу и применить. Сохранённые лежат в config/borshconfigs. */
public final class ConfigCodes {
    private static final String PREFIX = "BVC1.";
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("borshconfigs");

    public static String export() {
        StringBuilder sb = new StringBuilder().append(Config.theme).append('|');
        for (boolean b : Config.ON) sb.append(b ? '1' : '0');
        sb.append('|');
        for (int i = 0; i < Config.VAL.length; i++) sb.append(i > 0 ? "," : "").append(Math.round(Config.VAL[i] * 1000));
        sb.append('|');
        for (int i = 0; i < Config.COL.length; i++) sb.append(i > 0 ? "," : "").append(Config.COL[i]);
        sb.append('|');
        for (int[] p : Config.POS) sb.append(p[0]).append(',').append(p[1]).append(',');
        byte[] raw = sb.toString().getBytes(StandardCharsets.UTF_8);
        Deflater d = new Deflater(9, true);
        d.setInput(raw); d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[512];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    public static boolean looksLikeCode(String s) { return s != null && s.trim().startsWith(PREFIX); }

    /** Применяет код. false — код повреждён или не от Borsh (текущие настройки при этом не меняются). */
    public static boolean apply(String code) {
        try {
            code = code.trim();
            if (!looksLikeCode(code)) return false;
            byte[] packed = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
            Inflater inf = new Inflater(true);
            inf.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            while (!inf.finished() && out.size() < 16384) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
            }
            inf.end();
            String[] part = out.toString(StandardCharsets.UTF_8).split("\\|", -1);
            if (part.length < 5) return false;
            int theme = Math.floorMod(Integer.parseInt(part[0]), Config.COLORS.length);
            boolean[] on = new boolean[Config.ON.length];
            System.arraycopy(Config.ON, 0, on, 0, on.length);
            for (int i = 0; i < Math.min(on.length, part[1].length()); i++) on[i] = part[1].charAt(i) == '1';
            float[] val = Config.VAL.clone();
            String[] v = part[2].split(",");
            for (int i = 0; i < Math.min(val.length, v.length); i++) val[i] = Math.max(0f, Math.min(1f, Integer.parseInt(v[i]) / 1000f));
            int[] col = Config.COL.clone();
            String[] cc = part[3].split(",");
            for (int i = 0; i < Math.min(col.length, cc.length); i++) col[i] = Math.max(-1, Math.min(Config.COLORS.length - 1, Integer.parseInt(cc[i])));
            String[] ps = part[4].split(",");
            int[][] pos = new int[4][2];
            for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) pos[i][k] = i * 2 + k < ps.length && !ps[i * 2 + k].isEmpty() ? Integer.parseInt(ps[i * 2 + k]) : 0;
            Config.theme = theme;
            System.arraycopy(on, 0, Config.ON, 0, on.length);
            System.arraycopy(val, 0, Config.VAL, 0, val.length);
            System.arraycopy(col, 0, Config.COL, 0, col.length);
            for (int i = 0; i < 4; i++) Config.POS[i] = pos[i];
            Config.save();
            return true;
        } catch (RuntimeException | DataFormatException e) { return false; }
    }

    public static String cleanName(String n) {
        n = n == null ? "" : n.trim().replaceAll("[^\\p{L}\\p{N} _-]", "");
        return n.length() > 24 ? n.substring(0, 24) : n;
    }

    public static boolean save(String name) {
        name = cleanName(name);
        if (name.isEmpty()) return false;
        try { Files.createDirectories(DIR); Files.writeString(DIR.resolve(name + ".txt"), export()); return true; }
        catch (IOException e) { return false; }
    }

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        try (var s = Files.exists(DIR) ? Files.list(DIR) : java.util.stream.Stream.<Path>empty()) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".txt")).forEach(n -> out.add(n.substring(0, n.length() - 4)));
        } catch (IOException ignored) {}
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static String read(String name) {
        try { return Files.readString(DIR.resolve(cleanName(name) + ".txt")).trim(); } catch (IOException e) { return null; }
    }

    public static void delete(String name) {
        try { Files.deleteIfExists(DIR.resolve(cleanName(name) + ".txt")); } catch (IOException ignored) {}
    }
}
