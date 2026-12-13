package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class SettingsScreen extends Screen {
    private final int id;
    public SettingsScreen(int id) { super(Text.literal(Config.NAMES[id])); this.id = id; }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = width / 2 - 100, y = height / 2 - 55, accent = 0xFF000000 | Config.color(id);
        Draw.round(c, x - 1, y - 1, 202, 112, 10, accent);
        Draw.round(c, x, y, 200, 110, 9, 0xF4101016);
        c.drawCenteredTextWithShadow(textRenderer, Config.NAMES[id], width / 2, y + 10, accent);
        if (Config.SLIDER[id] != null) {
            c.drawTextWithShadow(textRenderer, Config.SLIDER[id] + ": " + (int) (Config.VAL[id] * 100) + "%", x + 15, y + 28, 0xFFF5F0E6);
            Draw.round(c, x + 15, y + 42, 170, 6, 3, 0xFF2A2A34);
            Draw.round(c, x + 15, y + 42, Math.max(6, (int) (170 * Config.VAL[id])), 6, 3, accent);
        }
        if (Config.colored(id)) for (int i = -1; i < Config.COLORS.length; i++) {
            int cx = x + 30 + (i + 1) * 18;
            if (Config.COL[id] == i) Draw.round(c, cx - 2, y + 62, 18, 18, 9, 0xFFFFFFFF);
            Draw.round(c, cx, y + 64, 14, 14, 7, 0xFF000000 | (i < 0 ? Config.color() : Config.COLORS[i]));
            if (i < 0) c.drawCenteredTextWithShadow(textRenderer, "T", cx + 7, y + 67, 0xFFFFFFFF);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Esc — назад", width / 2, y + 92, 0xFF77777F);
    }

    private void slide(double mx, double my) {
        int x = width / 2 - 100, y = height / 2 - 55;
        if (Config.SLIDER[id] != null && my >= y + 36 && my <= y + 54)
            Config.VAL[id] = (float) Math.max(0, Math.min(1, (mx - x - 15) / 170));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        slide(mx, my);
        int x = width / 2 - 100, y = height / 2 - 55;
        if (Config.colored(id) && my >= y + 64 && my < y + 78) {
            int i = (int) Math.floor((mx - x - 30) / 18) - 1;
            if (i >= -1 && i < Config.COLORS.length) Config.COL[id] = i;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) { slide(mx, my); return true; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Borsh.menu.matchesKey(key, scan)) { client.setScreen(null); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
