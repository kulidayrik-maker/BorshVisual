package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

public class MenuScreen extends Screen {
    private final long opened = Util.getMeasuringTimeMs();
    private final float[] glow = new float[Config.NAMES.length];
    public MenuScreen() { super(Text.literal("Borsh Visual")); }

    private int bx(int i) { return width / 2 - 154 + (i % 3) * 104; }
    private int by(int i) { return height / 2 - 82 + (i / 3) * 20; }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 90);
        float t = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 300f);
        float ease = 1 - (1 - t) * (1 - t) * (1 - t);
        int x = width / 2 - 162, y = height / 2 - 112, accent = 0xFF000000 | Config.color();
        c.getMatrices().push();
        c.getMatrices().translate(0, (1 - ease) * 40, 0);
        for (int i = 4; i > 0; i--)
            Draw.round(c, x - i, y - i, 324 + i * 2, 214 + i * 2, 10 + i, (18 * (5 - i)) << 24 | Config.color());
        Draw.round(c, x, y, 324, 214, 10, 0xEC101016);
        c.drawCenteredTextWithShadow(textRenderer, "✦ BORSH VISUAL ✦", width / 2, y + 12, accent);
        c.fillGradient(x + 20, y + 26, x + 304, y + 27, accent, accent);
        for (int i = 0; i < Config.NAMES.length; i++) {
            boolean hover = over(mx, my, bx(i), by(i), 100);
            glow[i] += ((hover ? 1f : 0f) - glow[i]) * 0.2f;
            int base = Config.ON[i] ? accent : 0xFF202028;
            Draw.round(c, bx(i), by(i), 100, 18, 6, Draw.mix(base, 0xFFFFFFFF, glow[i] * 0.22f));
            c.drawCenteredTextWithShadow(textRenderer, Config.NAMES[i], bx(i) + 50, by(i) + 5,
                Config.ON[i] ? 0xFFFFFFFF : 0xFF9A9AA5);
        }
        for (int i = 0; i < Config.COLORS.length; i++) {
            int cx = width / 2 - 90 + i * 20, cy = y + 192;
            if (i == Config.theme) Draw.round(c, cx - 2, cy - 2, 18, 18, 9, 0xFFFFFFFF);
            Draw.round(c, cx, cy, 14, 14, 7, 0xFF000000 | Config.COLORS[i]);
        }
        c.drawCenteredTextWithShadow(textRenderer, "ПКМ — настройки", width / 2, y + 178, 0xFF77777F);
        Draw.round(c, x + 244, y + 190, 72, 18, 6, 0xFF2A2A34);
        c.drawCenteredTextWithShadow(textRenderer, "Двигать HUD", x + 280, y + 195, accent);
        c.getMatrices().pop();
    }

    private boolean over(double mx, double my, int x, int y, int w) {
        return mx >= x && mx < x + w && my >= y && my < y + 18;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < Config.NAMES.length; i++)
            if (over(mx, my, bx(i), by(i), 100)) {
                if (button == 1) client.setScreen(new SettingsScreen(i));
                else {
                    Config.ON[i] = !Config.ON[i];
                    Hud.notify(Config.NAMES[i] + (Config.ON[i] ? " включено" : " выключено"));
                }
                return true;
            }
        for (int i = 0; i < Config.COLORS.length; i++)
            if (over(mx, my, width / 2 - 90 + i * 20, height / 2 + 80, 14)) { Config.theme = i; return true; }
        if (over(mx, my, width / 2 + 82, height / 2 + 78, 72)) { client.setScreen(new HudScreen()); return true; }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Borsh.menu.matchesKey(key, scan)) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
