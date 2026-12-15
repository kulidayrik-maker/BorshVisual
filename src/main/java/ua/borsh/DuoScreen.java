package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

/** Меню совместных анимаций с другом, на которого смотришь (клавиша G). */
public class DuoScreen extends Screen {
    private static final int W = 280, ROW = 38;
    private final PlayerEntity partner;
    private final float[] glow = new float[Emotes.DUO_NAMES.length];

    public DuoScreen(PlayerEntity partner) { super(Text.literal("Совместные анимации")); this.partner = partner; }

    private int left() { return width / 2 - W / 2; }
    private int top() { return height / 2 - (Emotes.DUO_NAMES.length * ROW + 50) / 2; }
    private boolean hit(double mx, double my, int i) { return mx >= left() && mx < left() + W && my >= top() + 40 + i * ROW && my < top() + 40 + i * ROW + ROW - 4; }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top(), accent = Config.color();
        c.drawCenteredTextWithShadow(textRenderer, "СОВМЕСТНЫЕ АНИМАЦИИ", width / 2, y, 0xFFF5F0E6);
        c.drawCenteredTextWithShadow(textRenderer, Emotes.withBadge(partner.getName()), width / 2, y + 14, 0xFFB5A8AA);
        for (int i = 0; i < Emotes.DUO_NAMES.length; i++) {
            glow[i] += ((hit(mx, my, i) ? 1f : 0f) - glow[i]) * 0.25f;
            int ry = y + 40 + i * ROW - (int) (glow[i] * 2);
            Draw.round(c, x - 1, ry - 1, W + 2, ROW - 2, 9, Draw.mix(0xFF2A1F20, 0xFF000000 | accent, glow[i]));
            Draw.round(c, x, ry, W, ROW - 4, 8, 0xF4140C0E);
            c.drawTextWithShadow(textRenderer, Emotes.DUO_NAMES[i], x + 12, ry + 6, 0xFFF5F0E6);
            c.drawTextWithShadow(textRenderer, Emotes.DUO_ROLES[i], x + 12, ry + 18, 0xFF8E8082);
            c.drawTextWithShadow(textRenderer, "▶", x + W - 20, ry + 11, 0xFF000000 | accent);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Друг начнёт свою роль сам • шаг или прыжок останавливает", width / 2, y + 48 + Emotes.DUO_NAMES.length * ROW, 0xFF77747F);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < Emotes.DUO_NAMES.length; i++) if (hit(mx, my, i)) { Emotes.playDuo(i, partner); close(); return true; }
        return false;
    }
    @Override public boolean shouldPause() { return false; }
}
