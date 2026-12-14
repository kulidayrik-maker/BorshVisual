package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.List;

public class NotificationsScreen extends Screen {
    private int scroll;
    private static final int ROWS = 9;
    private int visibleRows() { return Math.max(1, Math.min(ROWS, (panelH() - 91) / 25)); }
    public NotificationsScreen() { super(Text.literal("Уведомления")); }
    private int panelW() { return Math.min(500, Math.max(280, width - 24)); }
    private int panelH() { return Math.min(330, Math.max(220, height - 24)); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 42);
        List<Hud.Notification> list = Hud.notifications();
        int x = left(), y = top(), w = panelW(), h = panelH(), accent = 0xFF000000 | Config.color();
        Draw.round(c, x - 4, y - 4, w + 8, h + 8, 16, 0x18000000);
        Draw.round(c, x, y, w, h, 14, 0xF5100F18);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x665D52A8);
        c.drawTextWithShadow(textRenderer, "✦  УВЕДОМЛЕНИЯ", x + 16, y + 14, accent);
        c.drawTextWithShadow(textRenderer, list.size() + " событий", x + 16, y + 29, 0xFF858090);
        boolean clearHover = in(mx, my, x + w - 92, y + 12, 76, 22);
        Draw.round(c, x + w - 92, y + 12, 76, 22, 7, clearHover ? 0xFF3B2633 : 0xFF28212C);
        c.drawCenteredTextWithShadow(textRenderer, "Очистить", x + w - 54, y + 20, 0xFFFFA0B1);
        Draw.round(c, x + 14, y + 48, w - 28, 1, 1, 0x332D293A);
        int rowH = 25, visible = visibleRows();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - visible)));
        for (int i = 0; i < visible; i++) {
            int index = scroll + i, ry = y + 57 + i * rowH;
            if (index >= list.size()) break;
            Hud.Notification n = list.get(index);
            boolean hover = in(mx, my, x + 12, ry, w - 24, 22);
            Draw.round(c, x + 12, ry, w - 24, 22, 7, hover ? 0xFF252230 : 0xFF1B1923);
            Draw.round(c, x + 18, ry + 6, 3, 10, 1, accent);
            int textW = Math.max(70, w - 120);
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(n.title, textW), x + 28, ry + 3, 0xFFF3EFFA);
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(n.message, textW), x + 28, ry + 12, 0xFF9994A5);
            String time = String.format(java.util.Locale.ROOT, "%tH:%tM", n.createdAt, n.createdAt);
            c.drawTextWithShadow(textRenderer, time, x + w - 48, ry + 7, 0xFF777282);
        }
        if (list.isEmpty()) {
            c.drawCenteredTextWithShadow(textRenderer, "Пока нет уведомлений", width / 2, y + h / 2 - 3, 0xFFAAA4B6);
            c.drawCenteredTextWithShadow(textRenderer, "Здесь появятся сообщения клиента", width / 2, y + h / 2 + 11, 0xFF6F6A7B);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Esc — назад  ·  колесо — прокрутка", width / 2, y + h - 18, 0xFF777282);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top(), w = panelW();
        if (in(mx, my, x + w - 92, y + 12, 76, 22)) { Hud.clearNotifications(); scroll = 0; return true; }
        return super.mouseClicked(mx, my, button);
    }
    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        int max = Math.max(0, Hud.notifications().size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int)Math.signum(vertical)));
        return true;
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || Borsh.menu.matchesKey(key, scan)) { client.setScreen(new MenuScreen()); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public boolean shouldPause() { return false; }
}
