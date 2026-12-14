package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class SettingsScreen extends Screen {
    private final int id;
    private boolean dragging;
    public SettingsScreen(int id) { super(Text.literal(Config.NAMES[id])); this.id = Math.max(0, Math.min(id, Config.NAMES.length - 1)); }

    private int panelW() { return Math.min(390, width - 24); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return height / 2 - 112; }
    private void updateSlider(double mx) {
        int x = left(), w = panelW();
        Config.VAL[id] = (float)Math.max(0, Math.min(1, (mx - (x + 22)) / (w - 44)));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top(), w = panelW(), accent = 0xFF000000 | Config.color(id);
        Draw.round(c, x - 4, y - 4, w + 8, 226, 16, 0x18000000);
        Draw.round(c, x, y, w, 218, 14, 0xF5100F18);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x665D52A8);
        Draw.round(c, x + 16, y + 15, 30, 30, 9, accent);
        c.drawCenteredTextWithShadow(textRenderer, "✦", x + 31, y + 25, 0xFFFFFFFF);
        c.drawTextWithShadow(textRenderer, "ПАРАМЕТРЫ ФУНКЦИИ", x + 56, y + 15, 0xFF8F899E);
        c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(Config.NAMES[id], w - 80), x + 56, y + 29, 0xFFF4F0FF);
        Draw.round(c, x + 16, y + 55, w - 32, 1, 1, 0x332D293A);

        int controlY = y + 70;
        if (Config.SLIDER[id] != null) {
            c.drawTextWithShadow(textRenderer, Config.SLIDER[id], x + 20, controlY, 0xFFE5E0F0);
            c.drawTextWithShadow(textRenderer, Math.round(Config.VAL[id] * 100) + "%", x + w - 48, controlY, accent);
            int sx = x + 22, sw = w - 44, sy = controlY + 25;
            Draw.round(c, sx, sy, sw, 7, 4, 0xFF302D3A);
            Draw.round(c, sx, sy, Math.max(7, (int)(sw * Config.VAL[id])), 7, 4, accent);
            Draw.round(c, sx + (int)(sw * Config.VAL[id]) - 5, sy - 4, 15, 15, 7, 0xFFF7F4FF);
            c.drawTextWithShadow(textRenderer, "МИНИМУМ", sx, sy + 15, 0xFF6F6A7B);
            c.drawTextWithShadow(textRenderer, "МАКСИМУМ", sx + sw - 54, sy + 15, 0xFF6F6A7B);
            controlY += 61;
        } else {
            c.drawTextWithShadow(textRenderer, "Состояние", x + 20, controlY, 0xFFE5E0F0);
            String status = Config.ON[id] ? "ВКЛЮЧЕНО" : "ВЫКЛЮЧЕНО";
            int pillW = 90;
            Draw.round(c, x + w - pillW - 18, controlY - 5, pillW, 20, 8, Config.ON[id] ? 0xFF253B32 : 0xFF332832);
            c.drawCenteredTextWithShadow(textRenderer, status, x + w - pillW / 2 - 18, controlY + 1,
                Config.ON[id] ? 0xFF9AE6B4 : 0xFFFFA7B5);
            controlY += 35;
        }
        if (Config.colored(id)) {
            c.drawTextWithShadow(textRenderer, "ЦВЕТ ЭФФЕКТА", x + 20, controlY, 0xFFAAA4B6);
            int count = Config.COLORS.length + 1;
            int step = Math.min(31, (w - 42) / count);
            int start = x + (w - (count * step)) / 2;
            for (int i = -1; i < Config.COLORS.length; i++) {
                int cx = start + (i + 1) * step;
                int color = i < 0 ? Config.color() : Config.COLORS[i];
                if (Config.COL[id] == i) Draw.round(c, cx - 3, controlY + 17, 22, 22, 11, 0xFFFFFFFF);
                Draw.round(c, cx, controlY + 20, 16, 16, 8, 0xFF000000 | color);
            }
            controlY += 48;
        }
        int buttonY = y + 176;
        Draw.round(c, x + 16, buttonY, w - 32, 24, 8, 0xFF24212F);
        c.drawCenteredTextWithShadow(textRenderer, Config.ON[id] ? "ОТКЛЮЧИТЬ ФУНКЦИЮ" : "ВКЛЮЧИТЬ ФУНКЦИЮ", width / 2, buttonY + 8, accent);
        c.drawCenteredTextWithShadow(textRenderer, "Esc — назад  ·  Изменения сохраняются автоматически", width / 2, y + 205, 0xFF777282);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int x = left(), y = top(), w = panelW();
            if (Config.SLIDER[id] != null && my >= y + 89 && my <= y + 112) {
                dragging = true; updateSlider(mx); return true;
            }
            if (Config.colored(id)) {
                int controlY = y + (Config.SLIDER[id] != null ? 131 : 105);
                if (my >= controlY + 12 && my <= controlY + 43) {
                    int count = Config.COLORS.length + 1;
                    int step = Math.min(31, (w - 42) / count);
                    int start = x + (w - count * step) / 2;
                    int choice = (int)Math.floor((mx - start) / (double)step) - 1;
                    if (choice >= -1 && choice < Config.COLORS.length) { Config.COL[id] = choice; Config.save(); return true; }
                }
            }
            if (my >= y + 176 && my <= y + 202) { Config.ON[id] = !Config.ON[id]; Hud.notify(Config.NAMES[id] + (Config.ON[id] ? " включено" : " выключено")); Config.save(); return true; }
        }
        return super.mouseClicked(mx, my, button);
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging) return false; updateSlider(mx); return true;
    }
    @Override public boolean mouseReleased(double mx, double my, int button) { dragging = false; Config.save(); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || Borsh.menu.matchesKey(key, scan)) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
