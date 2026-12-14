package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Borsh Visual advanced cosmetics, kill effects and HUD workspace. */
public class V17Screen extends Screen {
    private int page = 0;
    private int selectedHud = 0;
    private static final String[] PAGES = {"Косметика", "Kill Effects", "HUD Editor"};
    private static final String[] KILLS = {"SHAHED", "Lightning", "Black Hole", "Soul Fire", "Void", "Meteor"};
    private static final String[] HUD = {"Watermark", "FPS / Ping", "Target HUD", "Coordinates"};
    public V17Screen() { super(Text.literal("Borsh Visual — Advanced")); }
    private int panelW() { return Math.min(460, Math.max(310, width - 24)); }
    private int panelH() { return Math.min(300, Math.max(240, height - 24)); }
    private int x() { return (width - panelW()) / 2; }
    private int y() { return (height - panelH()) / 2; }
    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }
    private void button(DrawContext c, int mx, int my, int x, int y, int w, int h, String label, boolean selected) {
        boolean hover = hit(mx, my, x, y, w, h);
        Draw.round(c, x, y, w, h, 7, selected ? 0xFF3B2E55 : hover ? 0xFF302B3D : 0xFF211F2B);
        if (selected) Draw.round(c, x, y + 3, 2, h - 6, 1, 0xFFB388FF);
        c.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(label, w - 12), x + w / 2, y + (h - 8) / 2,
            selected || hover ? 0xFFFFFFFF : 0xFFCEC9D9);
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 38);
        int x = x(), y = y(), w = panelW(), h = panelH(), accent = 0xFF000000 | Config.color();
        Draw.round(c, x - 4, y - 4, w + 8, h + 8, 16, 0x18000000);
        Draw.round(c, x, y, w, h, 14, 0xF5100F18);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x665D52A8);
        Draw.round(c, x + 14, y + 12, 32, 32, 9, accent);
        c.drawCenteredTextWithShadow(textRenderer, "BV", x + 30, y + 23, 0xFFFFFFFF);
        c.drawTextWithShadow(textRenderer, "ADVANCED VISUALS", x + 56, y + 14, 0xFFF4F0FF);
        c.drawTextWithShadow(textRenderer, "Косметика · эффекты · расположение HUD", x + 56, y + 28, 0xFF858090);
        int tabW = (w - 36) / 3;
        for (int i = 0; i < PAGES.length; i++) {
            int bx = x + 14 + i * (tabW + 4), by = y + 53;
            button(c, mx, my, bx, by, tabW, 22, PAGES[i], page == i);
        }
        Draw.round(c, x + 14, y + 81, w - 28, 1, 1, 0x332D293A);

        if (page == 0) {
            c.drawTextWithShadow(textRenderer, "АУРА", x + 18, y + 96, 0xFFAAA4B6);
            c.drawTextWithShadow(textRenderer, Cosmetics.AURAS[Cosmetics.aura], x + 18, y + 112, 0xFFF4F0FF);
            c.drawTextWithShadow(textRenderer, "КРЫЛЬЯ", x + w / 2 + 8, y + 96, 0xFFAAA4B6);
            c.drawTextWithShadow(textRenderer, Cosmetics.WINGS[Cosmetics.wings], x + w / 2 + 8, y + 112, 0xFFF4F0FF);
            int half = (w - 46) / 2;
            button(c, mx, my, x + 16, y + 137, half, 24, "Сменить ауру", false);
            button(c, mx, my, x + 30 + half, y + 137, half, 24, "Сменить крылья", false);
            button(c, mx, my, x + 16, y + 168, half, 24, "Аура: " + (Cosmetics.auraEnabled ? "ВКЛ" : "ВЫКЛ"), Cosmetics.auraEnabled);
            button(c, mx, my, x + 30 + half, y + 168, half, 24, "Крылья: " + (Cosmetics.wingsEnabled ? "ВКЛ" : "ВЫКЛ"), Cosmetics.wingsEnabled);
            c.drawTextWithShadow(textRenderer, "Косметика полностью открыта", x + 18, y + h - 31, 0xFFB8B0C8);
        } else if (page == 1) {
            c.drawTextWithShadow(textRenderer, "ВЫБЕРИ ЭФФЕКТ УБИЙСТВА", x + 18, y + 96, 0xFFAAA4B6);
            int gap = 8, bw = (w - 44) / 2;
            for (int i = 0; i < KILLS.length; i++) {
                int bx = x + 16 + (i % 2) * (bw + gap), by = y + 117 + (i / 2) * 29;
                button(c, mx, my, bx, by, bw, 23, KILLS[i], i == KillEffects.getSelected());
            }
            c.drawTextWithShadow(textRenderer, "ЛКМ — выбрать  ·  ПКМ — предпросмотр", x + 18, y + h - 31, 0xFF858090);
        } else {
            c.drawTextWithShadow(textRenderer, "ВЫБЕРИ ЭЛЕМЕНТ ДЛЯ НАСТРОЙКИ", x + 18, y + 96, 0xFFAAA4B6);
            int gap = 8, bw = (w - 44) / 2;
            for (int i = 0; i < HUD.length; i++) {
                int bx = x + 16 + (i % 2) * (bw + gap), by = y + 116 + (i / 2) * 27;
                button(c, mx, my, bx, by, bw, 22, HUD[i], selectedHud == i);
            }
            c.drawTextWithShadow(textRenderer, "X: " + Config.POS[selectedHud][0] + "     Y: " + Config.POS[selectedHud][1], x + 18, y + 174, 0xFFF0ECFA);
            int by = y + 194, bw2 = Math.min(72, (w - 44) / 4);
            button(c, mx, my, x + 16, by, bw2, 22, "←", false);
            button(c, mx, my, x + 24 + bw2, by, bw2, 22, "→", false);
            button(c, mx, my, x + 32 + bw2 * 2, by, bw2, 22, "↑", false);
            button(c, mx, my, x + 40 + bw2 * 3, by, bw2, 22, "↓", false);
        }
        c.drawTextWithShadow(textRenderer, "ESC — закрыть", x + w - 91, y + h - 16, 0xFF777282);
    }

    @Override public boolean mouseClicked(double mx, double my, int b) {
        int x = x(), y = y(), w = panelW();
        int tabW = (w - 36) / 3;
        for (int i = 0; i < PAGES.length; i++) {
            int bx = x + 14 + i * (tabW + 4);
            if (hit(mx, my, bx, y + 53, tabW, 22)) { page = i; return true; }
        }
        if (page == 0) {
            int half = (w - 46) / 2;
            if (hit(mx, my, x + 16, y + 137, half, 24)) Cosmetics.aura = (Cosmetics.aura + 1) % Cosmetics.AURAS.length;
            else if (hit(mx, my, x + 30 + half, y + 137, half, 24)) Cosmetics.wings = (Cosmetics.wings + 1) % Cosmetics.WINGS.length;
            else if (hit(mx, my, x + 16, y + 168, half, 24)) Cosmetics.auraEnabled = !Cosmetics.auraEnabled;
            else if (hit(mx, my, x + 30 + half, y + 168, half, 24)) Cosmetics.wingsEnabled = !Cosmetics.wingsEnabled;
            else return false;
            Cosmetics.save(); return true;
        }
        if (page == 1) {
            int gap = 8, bw = (w - 44) / 2;
            for (int i = 0; i < KILLS.length; i++) {
                int bx = x + 16 + (i % 2) * (bw + gap), by = y + 117 + (i / 2) * 29;
                if (hit(mx, my, bx, by, bw, 23)) {
                    if (b == 1) KillEffects.preview(client); else KillEffects.setSelected(i);
                    return true;
                }
            }
            return false;
        }
        int gap = 8, bw = (w - 44) / 2;
        for (int i = 0; i < HUD.length; i++) {
            int bx = x + 16 + (i % 2) * (bw + gap), by = y + 116 + (i / 2) * 27;
            if (hit(mx, my, bx, by, bw, 22)) { selectedHud = i; return true; }
        }
        int by = y + 194, bw2 = Math.min(72, (w - 44) / 4);
        if (hit(mx, my, x + 16, by, bw2, 22)) Config.POS[selectedHud][0] -= 2;
        else if (hit(mx, my, x + 24 + bw2, by, bw2, 22)) Config.POS[selectedHud][0] += 2;
        else if (hit(mx, my, x + 32 + bw2 * 2, by, bw2, 22)) Config.POS[selectedHud][1] -= 2;
        else if (hit(mx, my, x + 40 + bw2 * 3, by, bw2, 22)) Config.POS[selectedHud][1] += 2;
        else return false;
        Config.save(); return true;
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || Borsh.menu.matchesKey(key, scan)) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
