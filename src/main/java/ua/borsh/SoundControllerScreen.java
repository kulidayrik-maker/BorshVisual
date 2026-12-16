package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;

/** Compact sound mixer using vanilla client volume options. */
public final class SoundControllerScreen extends Screen {
    private static final SoundCategory[] CATEGORIES = {
        SoundCategory.MASTER, SoundCategory.MUSIC, SoundCategory.RECORDS, SoundCategory.WEATHER, SoundCategory.BLOCKS,
        SoundCategory.HOSTILE, SoundCategory.NEUTRAL, SoundCategory.PLAYERS, SoundCategory.AMBIENT,
        SoundCategory.VOICE
    };
    private static final String[] LABELS = {
        "Общая громкость", "Музыка", "Пластинки", "Погода", "Блоки", "Враждебные", "Нейтральные",
        "Игроки", "Окружение", "Голос"
    };

    public SoundControllerScreen() { super(Text.literal("BorshVisual Sound Controller")); }
    private int panelW() { return Math.min(420, width - 24); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return Math.max(12, (height - 328) / 2); }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top(), w = panelW();
        Draw.round(c, x - 5, y - 5, w + 10, 330, 18, 0x26000000);
        Draw.round(c, x, y, w, 320, 15, 0xF5121016);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x88E34B58);
        c.drawTextWithShadow(textRenderer, "BORSH / SOUND MIXER", x + 17, y + 14, 0xFFFF6873);
        c.drawTextWithShadow(textRenderer, "Настраивает только локальную громкость Minecraft", x + 17, y + 31, 0xFFB7AEB8);
        for (int i = 0; i < CATEGORIES.length; i++) {
            int ry = y + 54 + i * 24;
            double value = client.options.getSoundVolumeOption(CATEGORIES[i]).getValue();
            Draw.round(c, x + 13, ry, w - 26, 21, 6, 0xFF241E25);
            c.drawTextWithShadow(textRenderer, LABELS[i], x + 22, ry + 7, 0xFFEDE7EF);
            int barX = x + w - 116, barW = 48;
            Draw.round(c, barX, ry + 8, barW, 5, 2, 0xFF50434C);
            if (value > 0) Draw.round(c, barX, ry + 8, Math.max(1, (int)(barW * value)), 5, 2, 0xFFE34B58);
            c.drawTextWithShadow(textRenderer, Math.round(value * 100) + "%", x + w - 59, ry + 7, 0xFFFFC5CA);
            c.drawTextWithShadow(textRenderer, "−", x + w - 38, ry + 6, 0xFFFFFFFF);
            c.drawTextWithShadow(textRenderer, "+", x + w - 22, ry + 6, 0xFFFFFFFF);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Нажми − / + · ESC — назад", width / 2, y + 306, 0xFF9B909B);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 || button == 1) {
            int x = left(), y = top(), w = panelW();
            for (int i = 0; i < CATEGORIES.length; i++) {
                int ry = y + 54 + i * 24;
                if (my < ry || my >= ry + 21) continue;
                double current = client.options.getSoundVolumeOption(CATEGORIES[i]).getValue();
                double step = button == 1 ? .05 : .10;
                if (mx >= x + w - 43 && mx < x + w - 25) {
                    client.options.getSoundVolumeOption(CATEGORIES[i]).setValue(Math.max(0.0, current - step));
                    client.options.write();
                    return true;
                }
                if (mx >= x + w - 25 && mx < x + w - 8) {
                    client.options.getSoundVolumeOption(CATEGORIES[i]).setValue(Math.min(1.0, current + step));
                    client.options.write();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public boolean keyPressed(int key, int scan, int mods) { if (key == 256) { close(); return true; } return super.keyPressed(key, scan, mods); }
    @Override public boolean shouldPause() { return false; }
}
