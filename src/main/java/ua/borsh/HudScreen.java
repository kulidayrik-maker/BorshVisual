package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class HudScreen extends Screen {
    private static final String[] N = {"Инфо", "Клавиши", "Target", "Броня"};
    private int drag = -1;
    private double lx, ly;
    public HudScreen() { super(Text.literal("HUD")); }

    private int[] box(int i) {
        int[] b = switch (i) {
            case 0 -> new int[]{6, 6, 110, 40};
            case 1 -> new int[]{6, height - 74, 64, 64};
            case 2 -> new int[]{width / 2 + 20, height / 2 + 12, 130, 36};
            default -> new int[]{width / 2 + 10, height - 58, 72, 16};
        };
        b[0] += Config.POS[i][0]; b[1] += Config.POS[i][1];
        return b;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        for (int i = 0; i < 4; i++) {
            int[] b = box(i);
            c.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0x55000000 | Config.color());
            c.drawTextWithShadow(textRenderer, N[i], b[0] + 3, b[1] + 3, 0xFFFFFFFF);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Тяни мышкой. ПКМ — сброс, Esc — назад", width / 2, 20, 0xFFF5F0E6);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 4; i++) {
            int[] b = box(i);
            if (mx < b[0] || my < b[1] || mx > b[0] + b[2] || my > b[1] + b[3]) continue;
            if (button == 1) Config.POS[i][0] = Config.POS[i][1] = 0;
            else { drag = i; lx = mx; ly = my; }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag < 0) return false;
        int ox = (int) (mx - lx), oy = (int) (my - ly);
        Config.POS[drag][0] += ox; Config.POS[drag][1] += oy;
        lx += ox; ly += oy;
        return true;
    }

    @Override public boolean mouseReleased(double mx, double my, int button) { drag = -1; return true; }
    @Override public void close() { client.setScreen(new MenuScreen()); }
    @Override public void removed() { Config.save(); }
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Borsh.menu.matchesKey(key, scan)) { client.setScreen(null); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldPause() { return false; }
}
