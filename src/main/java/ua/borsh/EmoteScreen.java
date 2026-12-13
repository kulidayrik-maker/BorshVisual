package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class EmoteScreen extends Screen {
    private final float[] glow = new float[4];
    private static final String[] ICONS = {"❤", "✦", "♫", "≋"};
    public EmoteScreen() { super(Text.literal("Анимации")); }

    private int x(int i) { return width / 2 - 154 + i * 78; }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        c.drawCenteredTextWithShadow(textRenderer, "АНИМАЦИИ BORSH", width / 2, height / 2 - 58, 0xFFF5F0E6);
        for (int i = 0; i < 4; i++) {
            glow[i] += ((hit(mx, my, i) ? 1f : 0f) - glow[i]) * 0.2f;
            int y = height / 2 - 36 - (int) (glow[i] * 6);
            Draw.round(c, x(i) - 1, y - 1, 76, 74, 11, Draw.mix(0xFF2A2A34, 0xFF000000 | Config.color(), glow[i]));
            Draw.round(c, x(i), y, 74, 72, 10, 0xF4101016);
            c.drawCenteredTextWithShadow(textRenderer, ICONS[i], x(i) + 37, y + 22, 0xFF000000 | Config.color());
            c.drawCenteredTextWithShadow(textRenderer, Emotes.NAMES[i], x(i) + 37, y + 50, 0xFFF5F0E6);
        }
    }

    private boolean hit(double mx, double my, int i) {
        return mx >= x(i) && mx < x(i) + 74 && my >= height / 2 - 42 && my < height / 2 + 36;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 4; i++) if (hit(mx, my, i)) { Emotes.play(i); close(); return true; }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Borsh.menu.matchesKey(key, scan)) { client.setScreen(null); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldPause() { return false; }
}
