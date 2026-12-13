package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;

public class BorshTitle extends Screen {
    private static final String[] ITEMS = {"Одиночная игра", "Мультиплеер", "Визуалы", "Настройки", "Выход"};
    public BorshTitle() { super(Text.literal("Borsh Visual")); }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        c.fillGradient(0, 0, width, height, 0xFF0B0A18, Draw.mix(0xFF0B0A18, 0xFF000000 | Config.color(), 0.75f));
        double t = System.currentTimeMillis() / 1500.0;
        for (int x = 0; x < width; x += 4) {
            int y = (int) (height * 0.28 + Math.sin(x * 0.012 + t) * 22 + Math.sin(x * 0.031 - t) * 9);
            c.fillGradient(x, y - 40, x + 4, y, 0x00000000 | Config.color(), 0x55000000 | Config.color());
            c.fillGradient(x, y, x + 4, y + 30, 0x55000000 | Config.color(), 0x00000000 | Config.color());
        }
        Draw.snow(c, width, height, 160);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int cx = width / 2, top = height / 2 - 55;
        c.getMatrices().push();
        c.getMatrices().translate(cx, top - 34, 0);
        float pulse = 2.5f + (float) Math.sin(System.currentTimeMillis() / 600.0) * 0.08f;
        c.getMatrices().scale(pulse, pulse, 1);
        c.drawCenteredTextWithShadow(textRenderer, "BORSH VISUAL", 0, 0, 0xFFF5F0E6);
        c.fill(-34, 11, 34, 12, 0xFF5FBF4A);
        c.getMatrices().pop();
        for (int i = 0; i < ITEMS.length; i++) {
            int y = top + i * 24;
            boolean hover = over(mx, my, y);
            Draw.round(c, cx - 90, y, 180, 20, 6, hover ? 0xF0F5F0E6 : 0xB0101014);
            c.drawText(textRenderer, ITEMS[i], cx - textRenderer.getWidth(ITEMS[i]) / 2, y + 6,
                hover ? 0xFF121216 : 0xFFF5F0E6, false);
        }
    }

    private boolean over(double mx, double my, int y) {
        return mx >= width / 2 - 90 && mx < width / 2 + 90 && my >= y && my < y + 20;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; button == 0 && i < ITEMS.length; i++) {
            if (!over(mx, my, height / 2 - 55 + i * 24)) continue;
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
        if (Borsh.menu.matchesKey(key, scan)) { client.setScreen(new MenuScreen()); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
