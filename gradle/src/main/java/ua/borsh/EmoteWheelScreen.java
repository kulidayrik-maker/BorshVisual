package ua.borsh;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

/** Круговое меню анимаций: зажми B, наведи мышь на сектор и отпусти (или кликни). */
public class EmoteWheelScreen extends Screen {
    private static final String[] ICONS = {"☺", "✦", "♫", "★", "▣", "≋", "♥", "↘", "⚡", "➤"};
    private static final int R = 86, D = 38;
    private final long opened = System.currentTimeMillis();
    private int hover = -1;

    public EmoteWheelScreen() { super(Text.literal("Анимации")); }

    private int count() { return Emotes.NAMES.length; }
    private double angle(int i) { return -Math.PI / 2 + i * 2 * Math.PI / count(); }

    private int pick(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (Math.hypot(dx, dy) < 30) return -1;
        double a = Math.atan2(dy, dx) + Math.PI / 2, step = 2 * Math.PI / count();
        a = (a % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
        return (int) Math.round(a / step) % count();
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 170f), k = 1f - (1f - t) * (1f - t);
        hover = pick(mx, my);
        int cx = width / 2, cy = height / 2, accent = Config.color();
        int ring = (int) ((R + D / 2 + 10) * k);
        Draw.round(c, cx - ring, cy - ring, ring * 2, ring * 2, ring, 0xB0120A0C);
        int hole = (int) (34 * k);
        Draw.round(c, cx - hole, cy - hole, hole * 2, hole * 2, hole, 0xE0201416);
        for (int i = 0; i < count(); i++) {
            int x = cx + (int) (Math.cos(angle(i)) * R * k), y = cy + (int) (Math.sin(angle(i)) * R * k);
            boolean on = i == hover;
            int d = on ? D + 8 : D;
            Draw.round(c, x - d / 2 - 1, y - d / 2 - 1, d + 2, d + 2, d / 2 + 1, on ? (0xFF000000 | accent) : 0xFF3A2A2C);
            Draw.round(c, x - d / 2, y - d / 2, d, d, d / 2, on ? 0xFF3A1D22 : 0xFF1B1214);
            c.drawCenteredTextWithShadow(textRenderer, ICONS[i % ICONS.length], x, y - 4, on ? 0xFFFFFFFF : (0xFF000000 | accent));
        }
        String label = hover >= 0 ? Emotes.NAMES[hover] : Emotes.dancing() ? "Стоп" : "Анимации";
        c.drawCenteredTextWithShadow(textRenderer, label, cx, cy - 4, hover >= 0 ? 0xFFFFFFFF : 0xFF9A8A8C);
        c.drawCenteredTextWithShadow(textRenderer, "отпусти B — выбрать • в центре — остановить • ESC — закрыть", cx, cy + ring + 8, 0xFF7F7273);
    }

    private void choose() {
        if (hover >= 0) Emotes.play(hover);
        else if (Emotes.dancing()) Emotes.stop(client);
        close();
    }

    @Override public void tick() {
        int code = KeyBindingHelper.getBoundKeyOf(Borsh.wheel).getCode();
        if (!InputUtil.isKeyPressed(client.getWindow().getHandle(), code)) choose();
    }

    @Override public boolean mouseClicked(double mx, double my, int button) { hover = pick(mx, my); choose(); return true; }
    @Override public boolean shouldPause() { return false; }
}
