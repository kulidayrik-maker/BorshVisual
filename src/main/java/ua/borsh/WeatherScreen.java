package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Compact controls for the optional blue-rain atmosphere. */
public final class WeatherScreen extends Screen {
    public WeatherScreen() { super(Text.literal("BorshVisual Weather")); }
    private int panelW() { return Math.min(390, width - 24); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return Math.max(12, height / 2 - 112); }
    private void row(DrawContext c, int x, int y, int w, String title, String value, boolean active, int accent) {
        Draw.round(c, x, y, w, 38, 9, active ? 0xFF243B54 : 0xFF211F27);
        Draw.round(c, x + 1, y + 5, 3, 28, 2, active ? accent : 0xFF514B57);
        c.drawTextWithShadow(textRenderer, title, x + 13, y + 7, 0xFFF0F4FA);
        c.drawTextWithShadow(textRenderer, value, x + 13, y + 21, active ? 0xFF8DC9FF : 0xFF988F9D);
        Draw.round(c, x + w - 56, y + 9, 44, 20, 7, active ? 0xFF245B83 : 0xFF39343F);
        c.drawCenteredTextWithShadow(textRenderer, active ? "ON" : "OFF", x + w - 34, y + 15, 0xFFFFFFFF);
    }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top(), w = panelW(), accent = 0xFF4D9EFF;
        Draw.round(c, x - 5, y - 5, w + 10, 250, 18, 0x26000000);
        Draw.round(c, x, y, w, 240, 15, 0xF5121822);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x8873B9F5);
        c.drawTextWithShadow(textRenderer, "BORSH / WEATHER LAB", x + 17, y + 15, 0xFF78BFFF);
        c.drawTextWithShadow(textRenderer, "СИНИЙ ДОЖДЬ · МОКРЫЕ ПОВЕРХНОСТИ", x + 17, y + 32, 0xFFDCEBFA);
        row(c, x + 14, y + 58, w - 28, "Weather System", "Клиентская погода, сервер не меняется", WeatherSystem.enabled(), accent);
        row(c, x + 14, y + 102, w - 28, "Puddle Reflections", "Блики и контуры луж на блоках", WeatherSystem.puddles(), accent);
        Draw.round(c, x + 14, y + 146, w - 28, 34, 9, 0xFF242B38);
        c.drawTextWithShadow(textRenderer, "ИНТЕНСИВНОСТЬ ДОЖДЯ", x + 25, y + 158, 0xFFE6EDF8);
        String[] levels = {"LIGHT", "MEDIUM", "HEAVY"};
        c.drawTextWithShadow(textRenderer, levels[WeatherSystem.intensity() - 1], x + w - 93, y + 158, accent);
        c.drawCenteredTextWithShadow(textRenderer, "Нажми на строку, чтобы изменить настройку", width / 2, y + 192, 0xFF9BA9BA);
        c.drawCenteredTextWithShadow(textRenderer, "ESC — НАЗАД  ·  Эффекты отключаются в Ultra FPS", width / 2, y + 215, 0xFF7F8B9B);
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int x = left(), y = top(), w = panelW();
            if (mx >= x + 14 && mx < x + w - 14 && my >= y + 58 && my < y + 96) {
                WeatherSystem.setEnabled(!WeatherSystem.enabled());
                Config.ON[110] = WeatherSystem.enabled();
                Config.save();
                return true;
            }
            if (mx >= x + 14 && mx < x + w - 14 && my >= y + 102 && my < y + 140) { WeatherSystem.togglePuddles(); return true; }
            if (mx >= x + 14 && mx < x + w - 14 && my >= y + 146 && my < y + 180) { WeatherSystem.cycleIntensity(); return true; }
        }
        return super.mouseClicked(mx, my, button);
    }
    @Override public boolean keyPressed(int key, int scan, int mods) { if (key == 256) { close(); return true; } return super.keyPressed(key, scan, mods); }
    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public boolean shouldPause() { return false; }
}
