package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class HudScreen extends Screen {
    private static final String[] N = {"Инфо · FPS / Ping", "Клавиши", "Target HUD", "Броня"};
    private int drag = -1;
    private double lx, ly;
    public HudScreen() { super(Text.literal("HUD Editor")); }

    private int[] box(int i) {
        int[] b = switch (i) {
            case 0 -> new int[]{8, 8, 122, 42};
            case 1 -> new int[]{8, height - 82, 76, 68};
            case 2 -> new int[]{width / 2 + 22, height / 2 + 12, 148, 42};
            default -> new int[]{width / 2 + 12, height - 58, 84, 18};
        };
        b[0] += Config.POS[i][0]; b[1] += Config.POS[i][1];
        return b;
    }
    private static boolean inside(double mx, double my, int[] b) {
        return mx >= b[0] && my >= b[1] && mx < b[0] + b[2] && my < b[1] + b[3];
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        c.fillGradient(0, 0, width, height, 0xAA080711, 0x880C0A16);
        int accent = 0xFF000000 | Config.color();
        Draw.round(c, width / 2 - 150, 12, 300, 34, 11, 0xE914121D);
        c.drawCenteredTextWithShadow(textRenderer, "HUD EDITOR  ·  ПЕРЕТАЩИ БЛОКИ", width / 2, 23, 0xFFF2EDFF);
        c.drawCenteredTextWithShadow(textRenderer, "ЛКМ — переместить   ·   ПКМ — сбросить позицию   ·   Esc — выход", width / 2, 54, 0xFFAAA4B5);
        for (int i = 0; i < 4; i++) {
            int[] b = box(i); boolean hover = inside(mx, my, b);
            Draw.round(c, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 8,
                drag == i ? 0xAAFFFFFF : hover ? 0x774D456A : 0x55433D59);
            Draw.round(c, b[0], b[1], b[2], b[3], 6, 0xCC11101A);
            Draw.round(c, b[0], b[1], b[2], 2, 1, accent);
            c.drawTextWithShadow(textRenderer, N[i], b[0] + 7, b[1] + 7, 0xFFF4F0FF);
            c.drawTextWithShadow(textRenderer, i == 0 ? "144 FPS  ·  28 ms" : i == 1 ? "W  A  S  D" : i == 2 ? "Игрок  ♥  20/20" : "◆ ◆ ◆ ◆", b[0] + 7, b[1] + 21, 0xFFAAA4B8);
        }
        Draw.round(c, width / 2 - 78, height - 31, 156, 20, 8, 0xAA171520);
        c.drawCenteredTextWithShadow(textRenderer, "Позиции сохраняются автоматически", width / 2, height - 25, 0xFF8E899A);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 4; i++) {
            int[] b = box(i);
            if (!inside(mx, my, b)) continue;
            if (button == 1) { Config.POS[i][0] = 0; Config.POS[i][1] = 0; Config.save(); }
            else { drag = i; lx = mx; ly = my; }
            return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag < 0) return false;
        int ox = (int)(mx - lx), oy = (int)(my - ly);
        Config.POS[drag][0] += ox; Config.POS[drag][1] += oy;
        lx += ox; ly += oy;
        return true;
    }
    @Override public boolean mouseReleased(double mx, double my, int button) { drag = -1; Config.save(); return true; }
    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public void removed() { Config.save(); }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || Borsh.menu.matchesKey(key, scan)) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public boolean shouldPause() { return false; }
}
