package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/** Borsh Visual main menu: centered layout (PulseVisuals-like), red-white style. */
public class BorshTitle extends Screen {
    private static final Identifier LOGO = Identifier.of("borshvisual", "textures/gui/logo.png");
    private static final int LOGO_TW = 256, LOGO_TH = 160;
    private static final String[] ITEMS = {"Одиночная игра", "Сетевая игра", "Визуалы"};
    private static final String[] ICON_TIPS = {"Настройки", "Язык", "Друзья", "Party", "Выйти"};
    private final long opened = Util.getMeasuringTimeMs();

    // layout
    private int bw, bh = 24, bx, by0, gap = 6, iconY, iconS = 24, iconGap = 8, iconX0;

    public BorshTitle() { super(Text.literal("Borsh Visual")); }

    private void layout() {
        bw = Math.min(240, width - 40);
        bx = (width - bw) / 2;
        by0 = (int) (height * 0.42f);
        iconY = by0 + ITEMS.length * (bh + gap) + 14;
        int total = ICON_TIPS.length * iconS + (ICON_TIPS.length - 1) * iconGap;
        iconX0 = (width - total) / 2;
    }

    private boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        float t = Util.getMeasuringTimeMs() / 1000f;
        int accent = Config.color();
        c.fillGradient(0, 0, width, height, 0xFF0B0506, 0xFF1A090B);
        // soft red glow behind the logo
        int cx = width / 2, cy = (int) (height * 0.30f);
        for (int i = 0; i < 7; i++) {
            int r = 40 + i * 26;
            int a = (int) ((10 - i) * (1.2f + 0.3f * Math.sin(t * .8)));
            if (a < 1) continue;
            Draw.round(c, cx - r * 2, cy - r, r * 4, r * 2, r, (a << 24) | (accent & 0xFFFFFF));
        }
        Draw.snow(c, width, height, 70);
        // vignette
        c.fillGradient(0, 0, width, 40, 0xAA000000, 0x00000000);
        c.fillGradient(0, height - 60, width, height, 0x00000000, 0xCC000000);
    }

    private void scaledText(DrawContext c, String s, int x, int y, float scale, int color) {
        c.getMatrices().push();
        c.getMatrices().translate(x, y, 0);
        c.getMatrices().scale(scale, scale, 1f);
        c.drawTextWithShadow(textRenderer, s, 0, 0, color);
        c.getMatrices().pop();
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        layout();
        renderBackground(c, mx, my, delta);
        int accent = 0xFF000000 | Config.color();
        float intro = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 500f);
        float ease = 1f - (1f - intro) * (1f - intro) * (1f - intro);
        int alpha = (int) (255 * ease);
        int slide = (int) (10 * (1f - ease));

        // top-left: player pill
        String name = client.getSession().getUsername();
        int pw = textRenderer.getWidth(name) + 14;
        Draw.round(c, 12, 12, pw, 18, 6, 0x66000000);
        Draw.round(c, 17, 18, 6, 6, 2, accent);
        c.drawTextWithShadow(textRenderer, name, 28, 17, 0xFFFFFFFF);

        // top-right: BV pill
        String tag = "BV";
        int tw = textRenderer.getWidth(tag) + 14;
        Draw.round(c, width - tw - 12, 12, tw, 18, 6, 0x55E32936);
        c.drawTextWithShadow(textRenderer, tag, width - tw - 5, 17, 0xFFFFFFFF);

        // logo + title
        int logoH = 44, logoW = logoH * LOGO_TW / LOGO_TH;
        String title = "Borsh Visual";
        float ts = 2.0f;
        int titleW = (int) (textRenderer.getWidth(title) * ts);
        int total = logoW + 10 + titleW;
        int lx = (width - total) / 2;
        int ly = (int) (height * 0.30f) - logoH / 2 + slide;
        c.drawTexture(RenderLayer::getGuiTextured, LOGO, lx, ly, 0f, 0f, logoW, logoH,
            LOGO_TW, LOGO_TH, LOGO_TW, LOGO_TH, (alpha << 24) | 0xFFFFFF);
        scaledText(c, "Borsh", lx + logoW + 10, ly + 8, ts, (alpha << 24) | 0xFFFFFF);
        scaledText(c, "Visual", lx + logoW + 10 + (int) (textRenderer.getWidth("Borsh ") * ts), ly + 8, ts, (alpha << 24) | (accent & 0xFFFFFF));

        // main buttons
        for (int i = 0; i < ITEMS.length; i++) {
            int y = by0 + i * (bh + gap);
            boolean hover = inside(mx, my, bx, y, bw, bh);
            boolean hi = i == 2;
            int bg = hi ? (hover ? 0xFF7A1F29 : 0xFF5E1822) : (hover ? 0xFF2B1618 : 0xCC180D0F);
            Draw.round(c, bx, y, bw, bh, 7, bg);
            if (hi) Draw.round(c, bx, y, bw, 1, 1, 0xAAE32936);
            if (hover) Draw.round(c, bx, y + 5, 2, bh - 10, 1, accent);
            int col = hi ? 0xFFFF8E96 : (hover ? 0xFFFFFFFF : 0xFFC9BDBE);
            c.drawCenteredTextWithShadow(textRenderer, ITEMS[i], width / 2, y + (bh - 8) / 2, col);
        }

        // icon row
        String tip = null;
        for (int i = 0; i < ICON_TIPS.length; i++) {
            int x = iconX0 + i * (iconS + iconGap);
            boolean hover = inside(mx, my, x, iconY, iconS, iconS);
            Draw.round(c, x, iconY, iconS, iconS, 7, hover ? 0xFF2B1618 : 0xAA140A0B);
            icon(c, i, x, iconY, hover ? 0xFFFFFFFF : 0xFFB9A9AA, accent);
            if (hover) tip = ICON_TIPS[i];
        }
        if (tip != null) c.drawCenteredTextWithShadow(textRenderer, tip, width / 2, iconY + iconS + 6, 0xFFFF8E96);

        // bottom bar
        c.drawTextWithShadow(textRenderer, "Borsh Visual 1.21.4", 14, height - 20, 0xFF8E7A7B);
        String clock = java.time.LocalTime.now().withNano(0).toString();
        if (clock.length() == 5) clock += ":00";
        int cw = textRenderer.getWidth(clock);
        c.drawTextWithShadow(textRenderer, clock, width - cw - 14, height - 20, 0xFF8E7A7B);
        String fps = client.getCurrentFps() + " FPS";
        c.drawTextWithShadow(textRenderer, fps, width - cw - textRenderer.getWidth(fps) - 30, height - 20, 0xFF6E5A5B);
    }

    /** Simple vector-ish icons built from fills (no extra textures needed). */
    private void icon(DrawContext c, int i, int x, int y, int col, int accent) {
        int cx = x + iconS / 2, cy = y + iconS / 2;
        switch (i) {
            case 0 -> { // settings: sliders
                for (int k = 0; k < 3; k++) {
                    int ly = y + 7 + k * 5;
                    c.fill(x + 6, ly, x + iconS - 6, ly + 1, col);
                    int kx = x + 8 + ((k * 5) % 9);
                    Draw.round(c, kx, ly - 2, 5, 5, 2, k == 1 ? accent : col);
                }
            }
            case 1 -> c.drawCenteredTextWithShadow(textRenderer, "A", cx, cy - 4, col); // language
            case 2 -> { // friends
                Draw.round(c, cx - 7, cy - 6, 6, 6, 3, col);
                Draw.round(c, cx - 9, cy + 1, 10, 5, 2, col);
                Draw.round(c, cx + 2, cy - 5, 5, 5, 2, accent);
                Draw.round(c, cx + 1, cy + 2, 8, 4, 2, accent);
            }
            case 3 -> { // party: plus
                c.fill(cx - 1, cy - 6, cx + 1, cy + 6, col);
                c.fill(cx - 6, cy - 1, cx + 6, cy + 1, col);
            }
            default -> { // exit
                c.fill(x + 6, y + 6, x + 8, y + iconS - 6, col);
                c.fill(x + 6, y + 6, x + 13, y + 8, col);
                c.fill(x + 6, y + iconS - 8, x + 13, y + iconS - 6, col);
                c.fill(cx - 1, cy - 1, cx + 7, cy + 1, accent);
                c.fill(cx + 4, cy - 3, cx + 6, cy + 3, accent);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        layout();
        for (int i = 0; i < ITEMS.length; i++) {
            if (!inside(mx, my, bx, by0 + i * (bh + gap), bw, bh)) continue;
            switch (i) {
                case 0 -> client.setScreen(new SelectWorldScreen(this));
                case 1 -> client.setScreen(new MultiplayerScreen(this));
                default -> client.setScreen(new MenuScreen());
            }
            return true;
        }
        for (int i = 0; i < ICON_TIPS.length; i++) {
            if (!inside(mx, my, iconX0 + i * (iconS + iconGap), iconY, iconS, iconS)) continue;
            switch (i) {
                case 0 -> client.setScreen(new OptionsScreen(this, client.options));
                case 1 -> client.setScreen(new LanguageOptionsScreen(this, client.options, client.getLanguageManager()));
                case 2 -> client.setScreen(new FriendsScreen());
                case 3 -> client.setScreen(new PartyScreen());
                default -> client.scheduleStop();
            }
            return true;
        }
        return false;
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
