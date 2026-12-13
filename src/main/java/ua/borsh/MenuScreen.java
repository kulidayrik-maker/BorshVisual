package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Визуал", "HUD", "Утилиты"};
    private static final int[][] GROUPS = {
        {5, 6, 7, 8, 9, 10, 11, 13, 14, 24, 27, 28},
        {0, 1, 2, 3, 4, 15, 18, 20, 21, 22, 23, 29},
        {12, 16, 17, 19, 25, 26, 30}};
    private static int tab;
    private final long opened = Util.getMeasuringTimeMs();
    private final float[] state = new float[Config.NAMES.length];
    private int scroll;
    private static final String[] HELP = {"Название клиента", "Кадры и задержка", "Твоя броня на экране", "Активные эффекты",
        "Нажатые клавиши", "Искры при ударе", "След за тобой", "Кольцо при прыжке", "Шляпа, видна по F5", "Свой цвет неба",
        "Цвет и дальность тумана", "Свой прицел", "Приближение на C", "Снегопад вокруг", "Огоньки рядом", "Здоровье цели",
        "Время только для тебя", "Скорость взмаха", "Где ты и куда смотришь", "Подсказки о переключении",
        "Клики в секунду", "Время игры и часы", "Блоков в секунду", "Красные края экрана", "Растянутый экран", "Щелчок при ударе", "UwU при ударе",
        "Листья с деревьев", "Светло в темноте", "Сколько тотемов", "Прячет координаты"};
    public MenuScreen() {
        super(Text.literal("Borsh Visual"));
        for (int i = 0; i < state.length; i++) state[i] = Config.ON[i] ? 1 : 0;
    }

    private int left() { return width / 2 - 160; }
    private int top() { return height / 2 - 115; }
    private int rows() { return (GROUPS[tab].length + 1) / 2; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 70);
        float t = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 280f);
        float ease = 1 - (1 - t) * (1 - t) * (1 - t);
        int x = left(), y = top(), accent = 0xFF000000 | Config.color();
        String hint = "ПКМ или ••• — настройки";
        c.getMatrices().push();
        c.getMatrices().translate(0, (1 - ease) * 30, 0);
        for (int i = 3; i > 0; i--)
            Draw.round(c, x - i, y - i, 320 + i * 2, 230 + i * 2, 10 + i, (20 * (4 - i)) << 24 | Config.color());
        Draw.round(c, x, y, 320, 230, 10, 0xF513121A);
        c.drawTextWithShadow(textRenderer, "✦ BORSH", x + 12, y + 11, accent);
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 78 + i * 62;
            boolean sel = i == tab;
            if (sel) Draw.round(c, tx, y + 6, 58, 18, 6, 0xFF24222E);
            c.drawCenteredTextWithShadow(textRenderer, TABS[i], tx + 29, y + 11,
                sel || in(mx, my, tx, y + 6, 58, 18) ? 0xFFFFFFFF : 0xFF66636F);
            if (sel) c.fill(tx + 18, y + 25, tx + 40, y + 26, accent);
        }
        int[] g = GROUPS[tab];
        for (int n = scroll * 2; n < g.length && n < (scroll + 7) * 2; n++) {
            int i = g[n], rx = x + 6 + (n % 2) * 156, ry = y + 32 + (n / 2 - scroll) * 20;
            state[i] += ((Config.ON[i] ? 1f : 0f) - state[i]) * 0.2f;
            boolean hover = in(mx, my, rx, ry, 152, 18);
            if (hover) hint = HELP[i];
            if (Config.ON[i] || hover) Draw.round(c, rx, ry, 152, 18, 6, 0xFF1F1D28);
            c.drawTextWithShadow(textRenderer, Config.NAMES[i], rx + 7, ry + 5, Config.ON[i] ? 0xFFF5F0E6 : 0xFF6E6B78);
            c.drawTextWithShadow(textRenderer, "•••", rx + 108, ry + 5, 0xFF6E6B78);
            Draw.round(c, rx + 126, ry + 4, 20, 10, 5, Draw.mix(0xFF2C2A36, accent, state[i]));
            Draw.round(c, rx + 127 + (int) (state[i] * 10), ry + 5, 8, 8, 4, Draw.mix(0xFF77747F, 0xFFFFFFFF, state[i]));
        }
        c.drawCenteredTextWithShadow(textRenderer, rows() > 7 && hint.startsWith("ПКМ") ? hint + "  •  колесо — ещё" : hint,
            width / 2, y + 178, 0xFF77747F);
        for (int i = 0; i < Config.COLORS.length; i++) {
            int cx = width / 2 - 67 + i * 20;
            if (i == Config.theme) Draw.round(c, cx - 2, y + 191, 18, 18, 9, 0xFFFFFFFF);
            Draw.round(c, cx, y + 193, 14, 14, 7, 0xFF000000 | Config.COLORS[i]);
        }
        String[] buttons = {"Двигать HUD", "Анимации", "Друзья"};
        for (int i = 0; i < 3; i++) {
            int bx = width / 2 - 124 + i * 84;
            Draw.round(c, bx, y + 211, 80, 15, 6, in(mx, my, bx, y + 211, 80, 15) ? 0xFF34313F : 0xFF24222E);
            c.drawCenteredTextWithShadow(textRenderer, buttons[i], bx + 40, y + 215, accent);
        }
        c.getMatrices().pop();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top();
        for (int i = 0; i < TABS.length; i++)
            if (in(mx, my, x + 78 + i * 62, y + 6, 58, 18)) { tab = i; scroll = 0; return true; }
        int[] g = GROUPS[tab];
        for (int n = scroll * 2; n < g.length && n < (scroll + 7) * 2; n++) {
            int i = g[n], rx = x + 6 + (n % 2) * 156, ry = y + 32 + (n / 2 - scroll) * 20;
            if (!in(mx, my, rx, ry, 152, 18)) continue;
            if (button == 1 || in(mx, my, rx + 104, ry, 20, 18)) client.setScreen(new SettingsScreen(i));
            else {
                Config.ON[i] = !Config.ON[i];
                Hud.notify(Config.NAMES[i] + (Config.ON[i] ? " включено" : " выключено"));
            }
            return true;
        }
        for (int i = 0; i < Config.COLORS.length; i++)
            if (in(mx, my, width / 2 - 67 + i * 20, y + 193, 14, 14)) { Config.theme = i; return true; }
        if (in(mx, my, width / 2 - 124, y + 211, 80, 15)) { client.setScreen(new HudScreen()); return true; }
        if (in(mx, my, width / 2 - 40, y + 211, 80, 15)) { client.setScreen(new EmoteScreen()); return true; }
        if (in(mx, my, width / 2 + 44, y + 211, 80, 15)) { client.setScreen(new FriendsScreen()); return true; }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = Math.max(0, Math.min(Math.max(0, rows() - 7), scroll - (int) Math.signum(v)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Borsh.menu.matchesKey(key, scan)) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
