package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Визуал", "Частицы", "HUD", "3D", "Утилиты", "Party"};
    private static final int[][] GROUPS = {
        {5,6,9,10,11,13,14,24,27,28,31,32,33,34,35,36,37,38},
        {42,43,44,45,46,47,48,49,50,51,52,53,54,56,57},
        {0,1,2,3,4,15,18,20,21,22,23,29,59,60,61,62,63,64,65,66,67,68,69},
        {7,8,39,40,41,55,58,70,71,72,73,74,75},
        {12,16,17,19,25,26,30,76,77}
    };
    private static int tab;
    private final long opened = Util.getMeasuringTimeMs();
    private final float[] state = new float[Config.NAMES.length];
    private int scroll;

    private int panelW() { return Math.min(520, Math.max(260, width - 18)); }
    private int panelH() { return Math.min(360, Math.max(220, height - 18)); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private int columnsWidth() { return (panelW() - 34) / 2; }
    private int rowHeight() { return 22; }
    private int contentTop() { return top() + 67; }
    private int footerTop() { return top() + panelH() - 78; }
    private int visibleRows() { return Math.max(1, (footerTop() - contentTop() - 7) / rowHeight()); }
    private int rows() { return (GROUPS[tab].length + 1) / 2; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public MenuScreen() {
        super(Text.literal("Borsh Visual"));
        for (int i = 0; i < state.length; i++) state[i] = Config.ON[i] ? 1 : 0;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 48);
        int x = left(), y = top(), w = panelW(), h = panelH();
        int accent = 0xFF000000 | Config.color();
        float t = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 320f);
        float ease = 1 - (1 - t) * (1 - t) * (1 - t);
        c.getMatrices().push();
        c.getMatrices().translate(0, (1 - ease) * 18, 0);
        Draw.round(c, x - 5, y - 5, w + 10, h + 10, 17, 0x18000000);
        Draw.round(c, x, y, w, h, 14, 0xF5180F0F);
        Draw.round(c, x + 1, y + 1, w - 2, 1, 1, 0x66A85256);
        Draw.round(c, x + 12, y + 12, 34, 34, 10, accent);
        c.drawCenteredTextWithShadow(textRenderer, "BV", x + 29, y + 24, 0xFFFFFFFF);
        c.drawTextWithShadow(textRenderer, "BORSH VISUAL", x + 56, y + 12, 0xFFF5F1FF);
        c.drawTextWithShadow(textRenderer, "VISUAL CLIENT  •  1.21.4", x + 56, y + 26, 0xFF847172);
        int enabled = 0;
        for (boolean b : Config.ON) if (b) enabled++;
        c.drawTextWithShadow(textRenderer, enabled + " / " + Config.ON.length + " АКТИВНО", x + w - 105, y + 20, 0xFFBBA3A4);

        int tabW = Math.min(92, Math.max(30, (w - 48) / TABS.length));
        int tabsX = x + 12;
        for (int i = 0; i < TABS.length; i++) {
            int tx = tabsX + i * (tabW + 4), ty = y + 48;
            boolean selected = i == tab;
            boolean hover = in(mx, my, tx, ty, tabW, 21);
            Draw.round(c, tx, ty, tabW, 21, 7, selected ? 0xFF3A2425 : hover ? 0xFF2B1F20 : 0xFF211818);
            c.drawCenteredTextWithShadow(textRenderer, TABS[i], tx + tabW / 2, ty + 7,
                selected || hover ? 0xFFFFFFFF : 0xFF908081);
            if (selected) Draw.round(c, tx + tabW / 2 - 12, ty + 19, 24, 2, 1, accent);
        }
        Draw.round(c, x + 12, y + 72, w - 24, 1, 1, 0x333A292A);

        int[] group = GROUPS[tab];
        int colW = columnsWidth();
        int maxRows = visibleRows();
        String hint = "Нажми на функцию · ••• — параметры · колесо — прокрутка";
        for (int n = scroll * 2; n < group.length && n < (scroll + maxRows) * 2; n++) {
            int id = group[n];
            int col = n % 2, row = n / 2 - scroll;
            int rx = x + 12 + col * (colW + 8), ry = contentTop() + row * rowHeight();
            state[id] += ((Config.ON[id] ? 1f : 0f) - state[id]) * 0.22f;
            boolean hover = in(mx, my, rx, ry, colW, 20);
            if (hover) hint = Config.NAMES[id] + " — " + help(id);
            Draw.round(c, rx, ry, colW, 20, 7, Config.ON[id] ? 0xFF322122 : hover ? 0xFF291E1F : 0xFF211818);
            if (Config.ON[id]) Draw.round(c, rx, ry + 4, 2, 12, 1, accent);
            int nameColor = Config.ON[id] ? 0xFFF4F0FF : hover ? 0xFFE0DCEB : 0xFFAAA6B4;
            c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(Config.NAMES[id], colW - 67), rx + 9, ry + 6, nameColor);
            c.drawTextWithShadow(textRenderer, "•••", rx + colW - 47, ry + 6, 0xFF827273);
            Draw.round(c, rx + colW - 27, ry + 5, 20, 10, 5, Draw.mix(0xFF3F3233, accent, state[id]));
            Draw.round(c, rx + colW - 26 + (int)(state[id] * 10), ry + 6, 8, 8, 4,
                Draw.mix(0xFF948586, 0xFFFFFFFF, state[id]));
        }
        if (rows() > maxRows) {
            int trackY = contentTop(), trackH = maxRows * rowHeight() - 3;
            int thumbH = Math.max(14, trackH * maxRows / rows());
            int thumbY = trackY + (trackH - thumbH) * scroll / Math.max(1, rows() - maxRows);
            Draw.round(c, x + w - 7, trackY, 2, trackH, 1, 0x33FFFFFF);
            Draw.round(c, x + w - 7, thumbY, 2, thumbH, 1, accent);
        }
        int fy = footerTop();
        Draw.round(c, x + 12, fy - 5, w - 24, 1, 1, 0x333A292A);
        c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(hint, w - 28), x + 14, fy + 2, 0xFF948485);
        for (int i = 0; i < Config.COLORS.length; i++) {
            int cx = x + 14 + i * 19;
            if (i == Config.theme) Draw.round(c, cx - 2, fy + 18, 18, 18, 9, 0xFFFFFFFF);
            Draw.round(c, cx, fy + 20, 14, 14, 7, 0xFF000000 | Config.COLORS[i]);
        }
        String[] buttons = {"HUD", "Анимации", "Друзья", "События", "Профиль", "Party", "Configs"};
        int gap = 4, bw = Math.min(76, Math.max(30, (w - 24 - gap * 6) / 7));
        int total = bw * 7 + gap * 6;
        int bx0 = x + (w - total) / 2;
        for (int i = 0; i < buttons.length; i++) {
            int bx = bx0 + i * (bw + gap), by = fy + 42;
            boolean hover = in(mx, my, bx, by, bw, 19);
            Draw.round(c, bx, by, bw, 19, 7, hover ? 0xFF443031 : 0xFF2B1F20);
            c.drawCenteredTextWithShadow(textRenderer, buttons[i], bx + bw / 2, by + 6,
                hover ? 0xFFFFFFFF : 0xFFB5B0C2);
        }
        c.getMatrices().pop();
    }

    private String help(int id) {
        return switch (id) {
            case 34 -> "снижает нагрузку от декоративных эффектов";
            case 35 -> "скрывает огонь на экране, не отключая урон";
            case 36 -> "убирает тряску камеры";
            case 37 -> "скрывает локальные осадки";
            case 38 -> "убирает оверлей тыквы";
            case 8 -> "3D-геометрия конуса над персонажем, без частиц";
            case 7, 39, 40, 55 -> "геометрические 3D-кольца прыжка и приземления";
            case 41, 58, 70, 71 -> "объёмная геометрия вокруг персонажа";
            case 59 -> "компас направлений над прицелом";
            case 60 -> "износ надетой брони с цветными шкалами";
            case 61 -> "полоса перезарядки удара";
            case 62, 63 -> "мини-график производительности";
            case 64 -> "четырёхсегментный прицел с динамическим зазором";
            case 65 -> "название и координаты блока под прицелом";
            case 66 -> "предмет в руке и его прочность";
            case 67, 68 -> "индикатор состояния движения";
            case 69 -> "дистанция до цели в Target HUD";
            case 72 -> "линии от камеры к другим игрокам";
            case 73 -> "трёхмерные контуры игроков";
            case 74 -> "геометрические маркеры выпавших предметов";
            case 75 -> "анимированный плащ из собственной 3D-геометрии";
            case 76 -> "показывает короткие фразы друзей в уведомлениях";
            case 77 -> "показывает геометрические граффити-метки друзей";
            default -> "включить или открыть параметры";
        };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top(), w = panelW(), fy = footerTop();
        int tabW = Math.min(92, Math.max(30, (w - 48) / TABS.length));
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 12 + i * (tabW + 4), ty = y + 48;
            if (in(mx, my, tx, ty, tabW, 21)) {
                if (i == 5) client.setScreen(new PartyScreen());
                else { tab = i; scroll = 0; }
                return true;
            }
        }
        int[] group = GROUPS[tab];
        int colW = columnsWidth(), maxRows = visibleRows();
        for (int n = scroll * 2; n < group.length && n < (scroll + maxRows) * 2; n++) {
            int id = group[n], col = n % 2, row = n / 2 - scroll;
            int rx = x + 12 + col * (colW + 8), ry = contentTop() + row * rowHeight();
            if (!in(mx, my, rx, ry, colW, 20)) continue;
            if (button == 1 || in(mx, my, rx + colW - 51, ry, 51, 20)) client.setScreen(new SettingsScreen(id));
            else {
                Config.ON[id] = !Config.ON[id];
                Hud.notify(Config.NAMES[id] + (Config.ON[id] ? " включено" : " выключено"));
            }
            return true;
        }
        for (int i = 0; i < Config.COLORS.length; i++) {
            int cx = x + 14 + i * 19;
            if (in(mx, my, cx - 2, fy + 17, 18, 20)) { Config.theme = i; Config.save(); return true; }
        }
        String[] buttons = {"HUD", "Анимации", "Друзья", "События", "Профиль", "Party", "Configs"};
        int gap = 4, bw = Math.min(76, Math.max(30, (w - 24 - gap * 6) / 7)), total = bw * 7 + gap * 6;
        int bx0 = x + (w - total) / 2;
        for (int i = 0; i < buttons.length; i++) {
            int bx = bx0 + i * (bw + gap), by = fy + 42;
            if (!in(mx, my, bx, by, bw, 19)) continue;
            switch (i) {
                case 0 -> client.setScreen(new HudScreen());
                case 1 -> client.setScreen(new EmoteScreen());
                case 2 -> client.setScreen(new FriendsScreen());
                case 3 -> client.setScreen(new NotificationsScreen());
                case 4 -> client.setScreen(new V17Screen());
                case 5 -> client.setScreen(new PartyScreen());
                default -> client.setScreen(new ConfigsScreen());
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        int max = Math.max(0, rows() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void removed() { Config.save(); }
    @Override public boolean shouldPause() { return false; }
}
