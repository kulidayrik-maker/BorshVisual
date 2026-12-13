package ua.borsh;
import net.minecraft.client.gui.DrawContext;

public class Draw {
    public static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) {
            int x = a >>> s & 255, y = b >>> s & 255;
            out |= (int) (x + (y - x) * t) << s;
        }
        return out;
    }

    public static void snow(DrawContext c, int w, int h, int count) {
        double t = System.currentTimeMillis() / 1000.0;
        for (int i = 0; i < count; i++) {
            int size = 1 + i % 3;
            double y = (i * 53.7 + t * (10 + size * 9)) % (h + 10) - 5;
            double x = Math.floorMod(i * 97, w) + Math.sin(t * 0.8 + i) * 8;
            round(c, (int) x, (int) y, size + 1, size + 1, (size + 1) / 2, (60 + size * 55) << 24 | 0xFFFFFF);
        }
    }

    public static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
    }
}
