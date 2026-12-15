package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class EmoteScreen extends Screen {
    private static final int W = 92, H = 56, GAP = 8, COLS = 3;
    private final float[] glow = new float[Emotes.NAMES.length];
    private static final String[] ICONS = {"☺", "✦", "♫", "★", "▣", "≋", "♥", "↘", "⚡", "➤"};
    public EmoteScreen() { super(Text.literal("Анимации")); }

    private int rows() { return (Emotes.NAMES.length + COLS - 1) / COLS; }
    private int x(int i) { return width / 2 - (COLS * W + (COLS - 1) * GAP) / 2 + i % COLS * (W + GAP); }
    private int y(int i) { return height / 2 - (rows() * H + (rows() - 1) * GAP) / 2 + i / COLS * (H + GAP); }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        c.drawCenteredTextWithShadow(textRenderer, "АНИМАЦИИ BORSH", width / 2, y(0) - 22, 0xFFF5F0E6);
        for (int i = 0; i < Emotes.NAMES.length; i++) {
            glow[i] += ((hit(mx, my, i) ? 1f : 0f) - glow[i]) * 0.2f;
            int x = x(i), y = y(i) - (int) (glow[i] * 4);
            Draw.round(c, x - 1, y - 1, W + 2, H + 2, 11, Draw.mix(0xFF342A2A, 0xFF000000 | Config.color(), glow[i]));
            Draw.round(c, x, y, W, H, 10, 0xF4161010);
            c.drawCenteredTextWithShadow(textRenderer, ICONS[i], x + W / 2, y + 14, 0xFF000000 | Config.color());
            c.drawCenteredTextWithShadow(textRenderer, Emotes.NAMES[i], x + W / 2, y + 36, 0xFFF5F0E6);
        }
        int by = y(rows() - 1) + H + 12;
        c.drawCenteredTextWithShadow(textRenderer, "Видят только друзья с Borsh Visual • шаг или прыжок останавливает",
            width / 2, by, 0xFF77747F);
        if (!Emotes.configured())
            c.drawCenteredTextWithShadow(textRenderer, "Сервер синхронизации не задан — анимацию видишь только ты",
                width / 2, by + 12, 0xFFFFB74D);
    }

    private boolean hit(double mx, double my, int i) {
        return mx >= x(i) && mx < x(i) + W && my >= y(i) && my < y(i) + H;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < Emotes.NAMES.length; i++) if (hit(mx, my, i)) { Emotes.play(i); close(); return true; }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { client.setScreen(null); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldPause() { return false; }
}
