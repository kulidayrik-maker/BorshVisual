package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Configs: сохранить настройки под именем, поделиться кодом BVC1.… или применить чужой. */
public class ConfigsScreen extends Screen {
    private static final int ROWS = 6, W = 330;
    private String input = "", status = "";
    private int scroll;
    private List<String> list = ConfigCodes.list();

    public ConfigsScreen() { super(Text.literal("Configs")); }
    private int left() { return width / 2 - W / 2; }
    private int top() { return height / 2 - 125; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void button(DrawContext c, int mx, int my, int x, int y, int w, String label, boolean main) {
        boolean hover = in(mx, my, x, y, w, 18);
        Draw.round(c, x, y, w, 18, 6, main ? (hover ? 0xFF000000 | Config.color() : Draw.mix(0xFF2B1F20, 0xFF000000 | Config.color(), .55f)) : (hover ? 0xFF443031 : 0xFF2B1F20));
        c.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 5, 0xFFF5F0E6);
    }

    private void primary() {
        if (ConfigCodes.looksLikeCode(input)) { status = ConfigCodes.apply(input) ? "Конфиг применён" : "Код повреждён"; if (status.startsWith("Конфиг")) input = ""; }
        else if (ConfigCodes.save(input)) { status = "Сохранено: " + ConfigCodes.cleanName(input); input = ""; list = ConfigCodes.list(); }
        else status = "Введи имя конфига (буквы и цифры)";
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top(), accent = 0xFF000000 | Config.color();
        for (int i = 3; i > 0; i--) Draw.round(c, x - i, y - i, W + i * 2, 250 + i * 2, 10 + i, (20 * (4 - i)) << 24 | Config.color());
        Draw.round(c, x, y, W, 250, 10, 0xF5120A0C);
        c.drawTextWithShadow(textRenderer, "✦ CONFIGS", x + 12, y + 11, accent);
        c.drawTextWithShadow(textRenderer, "коды настроек — как в Pulse", x + 120, y + 11, 0xFF66636F);
        Draw.round(c, x + 12, y + 28, W - 24, 18, 6, 0xFF1F1618);
        boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
        String shown = input.length() > 44 ? "…" + input.substring(input.length() - 43) : input;
        if (input.isEmpty()) c.drawTextWithShadow(textRenderer, "имя конфига или код BVC1.…", x + 19, y + 33, 0xFF55525F);
        else c.drawTextWithShadow(textRenderer, shown + (blink ? "_" : ""), x + 19, y + 33, 0xFFF5F0E6);
        button(c, mx, my, x + 12, y + 52, 100, ConfigCodes.looksLikeCode(input) ? "Применить" : "Сохранить", true);
        button(c, mx, my, x + 118, y + 52, 100, "Копировать код", false);
        button(c, mx, my, x + 224, y + 52, 94, "Вставить", false);
        c.drawTextWithShadow(textRenderer, status.isEmpty() ? "Текущие настройки HUD, цвета и позиции" : status, x + 14, y + 76, status.isEmpty() ? 0xFF77747F : accent);
        c.drawTextWithShadow(textRenderer, "Мои конфиги (" + list.size() + ")", x + 12, y + 92, 0xFFF5F0E6);
        for (int n = 0; n < ROWS && scroll + n < list.size(); n++) {
            int ry = y + 106 + n * 21;
            String name = list.get(scroll + n);
            Draw.round(c, x + 8, ry, W - 16, 19, 6, in(mx, my, x + 8, ry, W - 16, 19) ? 0xFF24191B : 0xFF1B1214);
            c.drawTextWithShadow(textRenderer, name, x + 16, ry + 6, 0xFFF5F0E6);
            c.drawTextWithShadow(textRenderer, "Загрузить", x + W - 138, ry + 6, in(mx, my, x + W - 142, ry, 60, 19) ? accent : 0xFFB5A8AA);
            c.drawTextWithShadow(textRenderer, "Код", x + W - 74, ry + 6, in(mx, my, x + W - 80, ry, 34, 19) ? accent : 0xFFB5A8AA);
            c.drawTextWithShadow(textRenderer, "×", x + W - 28, ry + 6, in(mx, my, x + W - 34, ry, 22, 19) ? 0xFFFF5252 : 0xFF6E6B78);
        }
        if (list.isEmpty()) c.drawTextWithShadow(textRenderer, "Пока нет сохранённых конфигов", x + 16, y + 112, 0xFF55525F);
        c.drawCenteredTextWithShadow(textRenderer, "Ctrl+V — вставить код • Enter — сохранить/применить", width / 2, y + 236, 0xFF77747F);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top();
        if (in(mx, my, x + 12, y + 52, 100, 18)) { primary(); return true; }
        if (in(mx, my, x + 118, y + 52, 100, 18)) { client.keyboard.setClipboard(ConfigCodes.export()); status = "Код скопирован — отправь его другу"; return true; }
        if (in(mx, my, x + 224, y + 52, 94, 18)) { String clip = client.keyboard.getClipboard(); input = clip == null ? "" : clip.trim(); if (ConfigCodes.looksLikeCode(input)) primary(); else status = "В буфере нет кода BVC1.…"; return true; }
        for (int n = 0; n < ROWS && scroll + n < list.size(); n++) {
            int ry = y + 106 + n * 21;
            String name = list.get(scroll + n);
            if (in(mx, my, x + W - 142, ry, 60, 19)) { String code = ConfigCodes.read(name); status = code != null && ConfigCodes.apply(code) ? "Загружено: " + name : "Файл повреждён"; return true; }
            if (in(mx, my, x + W - 80, ry, 34, 19)) { String code = ConfigCodes.read(name); if (code != null) { client.keyboard.setClipboard(code); status = "Код «" + name + "» скопирован"; } return true; }
            if (in(mx, my, x + W - 34, ry, 22, 19)) { ConfigCodes.delete(name); list = ConfigCodes.list(); scroll = Math.max(0, Math.min(scroll, list.size() - ROWS)); status = "Удалено: " + name; return true; }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = Math.max(0, Math.min(Math.max(0, list.size() - ROWS), scroll - (int) Math.signum(v)));
        return true;
    }

    @Override public boolean charTyped(char chr, int mods) {
        if (chr >= 32 && input.length() < 600) { input += chr; return true; }
        return false;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_V && Screen.hasControlDown()) { String clip = client.keyboard.getClipboard(); if (clip != null) input = (input + clip.trim()).substring(0, Math.min(600, (input + clip.trim()).length())); return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE) { if (!input.isEmpty()) input = input.substring(0, input.length() - 1); return true; }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { primary(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldPause() { return false; }
}
