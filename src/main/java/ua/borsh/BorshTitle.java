package ua.borsh;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/** Borsh Visual branded title screen replacing the vanilla main menu. */
public class BorshTitle extends Screen {
    private static final String[] ITEMS = {"Одиночная игра", "Сетевая игра", "Визуалы", "Настройки", "Выйти"};
    private static final String[] SUBS = {"Создай свой мир", "Играй с друзьями", "Настрой Borsh Visual", "Графика и управление", "Закрыть игру"};
    private final long opened = Util.getMeasuringTimeMs();

    public BorshTitle() { super(Text.literal("Borsh Visual")); }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        float t = Util.getMeasuringTimeMs() / 1000f;
        int accent = Config.color();
        c.fillGradient(0, 0, width, height, 0xFF090812, 0xFF100D24);
        c.fillGradient(0, 0, width, height / 2, 0xCC17113B, 0x00100D24);
        for (int i = 0; i < 9; i++) {
            int x = (int) (width * (i / 8.0) + Math.sin(t * .22 + i) * 32);
            int alpha = 9 + (int) (5 * (1 + Math.sin(t * .6 + i)));
            c.fillGradient(x - 70, 0, x + 70, height, alpha << 24 | accent, 0x00000000);
        }
        int cx = width * 3 / 4, cy = height / 2;
        for (int i = 0; i < 5; i++) {
            int r = 95 + i * 48;
            int color = ((12 + i * 3) << 24) | (accent & 0xFFFFFF);
            double phase = t * (i % 2 == 0 ? .12 : -.09);
            for (int p = 0; p < 120; p++) {
                double angle = p * Math.PI * 2 / 120.0 + phase;
                int x = cx + (int) (Math.cos(angle) * r);
                int y = cy + (int) (Math.sin(angle) * r * .55);
                c.fill(x, y, x + 2, y + 2, color);
            }
        }
        Draw.snow(c, width, height, 105);
        c.fill(0, height - 34, width, height, 0xAA080711);
        c.fill(0, height - 35, width, height - 34, 0x332D2850);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c, mx, my, delta);
        int accent = 0xFF000000 | Config.color();
        int panelW = Math.min(290, Math.max(230, width / 3));
        int left = Math.max(30, width / 12);
        int top = height / 2 - 112;
        float intro = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 550f);
        float ease = 1f - (1f - intro) * (1f - intro) * (1f - intro);
        c.getMatrices().push();
        c.getMatrices().translate(-18 * (1f - ease), 0, 0);

        Draw.round(c, left, top - 108, 48, 48, 13, accent);
        c.drawCenteredTextWithShadow(textRenderer, "BV", left + 24, top - 92, 0xFFFFFFFF);
        c.drawTextWithShadow(textRenderer, "BORSH", left + 62, top - 103, 0xFFF7F4FF);
        c.drawTextWithShadow(textRenderer, "VISUAL", left + 62, top - 87, accent);
        c.drawTextWithShadow(textRenderer, "CUSTOM MINECRAFT CLIENT", left + 62, top - 70, 0xFF77718F);

        Draw.round(c, left - 5, top - 8, panelW + 10, 232, 15, 0xD9100E1B);
        Draw.round(c, left - 5, top - 8, panelW + 10, 1, 1, 0x665D52A8);
        c.drawTextWithShadow(textRenderer, "ГЛАВНОЕ МЕНЮ", left + 12, top + 5, 0xFFAAA3D0);
        for (int i = 0; i < ITEMS.length; i++) {
            int y = top + 25 + i * 37;
            boolean hover = inside(mx, my, left + 7, y, panelW - 14, 31);
            Draw.round(c, left + 7, y, panelW - 14, 31, 8, hover ? 0xFF30265D : 0xAA1B1928);
            if (hover) Draw.round(c, left + 7, y, 3, 31, 2, accent);
            c.drawTextWithShadow(textRenderer, ITEMS[i], left + 20, y + 5, hover ? 0xFFFFFFFF : 0xFFE6E2F2);
            c.drawTextWithShadow(textRenderer, SUBS[i], left + 20, y + 17, 0xFF817B98);
            c.drawTextWithShadow(textRenderer, "›", left + panelW - 15, y + 8, hover ? accent : 0xFF68627D);
        }

        int cardW = Math.min(310, Math.max(220, width / 3));
        int cardX = width - cardW - Math.max(30, width / 12);
        int cardY = height / 2 - 105;
        Draw.round(c, cardX, cardY, cardW, 190, 15, 0xB8100E1D);
        Draw.round(c, cardX, cardY, cardW, 1, 1, 0x555D52A8);
        c.drawTextWithShadow(textRenderer, "ТВОЙ МИР. ТВОЙ СТИЛЬ.", cardX + 16, cardY + 17, 0xFFF0ECFF);
        c.drawTextWithShadow(textRenderer, "Borsh Visual расширяет Minecraft", cardX + 16, cardY + 39, 0xFF8F89A8);
        c.drawTextWithShadow(textRenderer, "под твой стиль игры.", cardX + 16, cardY + 52, 0xFF8F89A8);
        String[] features = {"Кастомные визуалы", "Настраиваемый HUD", "Анимации и косметика", "Персональные эффекты"};
        for (int i = 0; i < features.length; i++) {
            int y = cardY + 83 + i * 22;
            Draw.round(c, cardX + 16, y + 2, 7, 7, 4, accent);
            c.drawTextWithShadow(textRenderer, features[i], cardX + 31, y, 0xFFD8D3E9);
        }
        Draw.round(c, cardX, cardY + 202, cardW, 28, 8, 0x99100E1D);
        c.drawTextWithShadow(textRenderer, "FABRIC 1.21.4", cardX + 12, cardY + 212, 0xFF918BAA);
        c.drawTextWithShadow(textRenderer, "BETA • v20", cardX + cardW - 76, cardY + 212, accent);
        c.getMatrices().pop();
        c.drawTextWithShadow(textRenderer, "BORSH VISUAL  •  CUSTOM CLIENT", 14, height - 22, 0xFF68627D);
        String fps = net.minecraft.client.MinecraftClient.getInstance().getCurrentFps() + " FPS";
        c.drawTextWithShadow(textRenderer, fps, width - textRenderer.getWidth(fps) - 14, height - 22, 0xFF68627D);
    }

    private boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        int panelW = Math.min(290, Math.max(230, width / 3));
        int left = Math.max(30, width / 12);
        int top = height / 2 - 112;
        for (int i = 0; i < ITEMS.length; i++) {
            int y = top + 25 + i * 37;
            if (!inside(mx, my, left + 7, y, panelW - 14, 31)) continue;
            switch (i) {
                case 0 -> client.setScreen(new SelectWorldScreen(this));
                case 1 -> client.setScreen(new MultiplayerScreen(this));
                case 2 -> client.setScreen(new MenuScreen());
                case 3 -> client.setScreen(new OptionsScreen(this, client.options));
                default -> client.scheduleStop();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { return super.keyPressed(key, scan, mods); }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
