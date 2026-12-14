package ua.borsh;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;

public class FriendsScreen extends Screen {
    private static final int ROWS = 6;
    private String input = "", error = "";
    private int scrollF, scrollO;
    private List<String> friends = List.of(), others = List.of();
    private long refreshed;

    public FriendsScreen() { super(Text.literal("Друзья")); }

    private int left() { return width / 2 - 160; }
    private int top() { return height / 2 - 115; }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        if (now - refreshed < 500) return;
        refreshed = now;
        Friends.reloadIfChanged();
        friends = new ArrayList<>(Friends.names());
        friends.sort(Comparator.comparing((String n) -> !Emotes.online(n)).thenComparing(String.CASE_INSENSITIVE_ORDER));
        others = Emotes.nearby();
        scrollF = Math.max(0, Math.min(scrollF, friends.size() - ROWS));
        scrollO = Math.max(0, Math.min(scrollO, others.size() - ROWS));
    }

    private void add(String name) {
        name = name.trim();
        if (client.player != null && name.equalsIgnoreCase(client.player.getName().getString())) { error = "Это твой ник"; return; }
        if (!Friends.NICK.matcher(name).matches()) { error = "Ник: 3–16 символов, латиница, цифры и _"; return; }
        if (Friends.has(name)) { error = "Уже в друзьях"; return; }
        Friends.add(name);
        Hud.notify(name + " добавлен в друзья");
        input = "";
        error = "";
        refreshed = 0;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        Draw.snow(c, width, height, 70);
        refresh();
        int x = left(), y = top(), accent = 0xFF000000 | Config.color();
        for (int i = 3; i > 0; i--)
            Draw.round(c, x - i, y - i, 320 + i * 2, 230 + i * 2, 10 + i, (20 * (4 - i)) << 24 | Config.color());
        Draw.round(c, x, y, 320, 230, 10, 0xF513121A);
        c.drawTextWithShadow(textRenderer, "✦ ДРУЗЬЯ", x + 12, y + 11, accent);
        c.drawTextWithShadow(textRenderer, "видят питомца, косметику и анимации", x + 150, y + 11, 0xFF66636F);

        Draw.round(c, x + 12, y + 28, 216, 18, 6, 0xFF1F1D28);
        boolean blink = System.currentTimeMillis() / 500 % 2 == 0;
        if (input.isEmpty() && !blink) c.drawTextWithShadow(textRenderer, "ник друга", x + 19, y + 33, 0xFF55525F);
        else c.drawTextWithShadow(textRenderer, input + (blink ? "_" : ""), x + 19, y + 33, 0xFFF5F0E6);
        boolean hb = in(mx, my, x + 232, y + 28, 76, 18);
        Draw.round(c, x + 232, y + 28, 76, 18, 6, hb ? 0xFF34313F : 0xFF24222E);
        c.drawCenteredTextWithShadow(textRenderer, "Добавить", x + 270, y + 33, accent);
        if (!error.isEmpty()) c.drawTextWithShadow(textRenderer, error, x + 14, y + 50, 0xFFFF5252);

        c.drawTextWithShadow(textRenderer, "Мои друзья (" + friends.size() + ")", x + 12, y + 64, 0xFFF5F0E6);
        c.drawTextWithShadow(textRenderer, "Borsh на сервере", x + 168, y + 64, 0xFFF5F0E6);
        for (int n = 0; n < ROWS; n++) {
            int ry = y + 78 + n * 20;
            if (scrollF + n < friends.size()) {
                String name = friends.get(scrollF + n);
                boolean on = Emotes.online(name), hover = in(mx, my, x + 8, ry, 148, 18);
                Draw.round(c, x + 8, ry, 148, 18, 6, hover ? 0xFF24222E : 0xFF1B1923);
                Draw.round(c, x + 15, ry + 6, 6, 6, 3, on ? 0xFF5FBF4A : 0xFF55525F);
                c.drawTextWithShadow(textRenderer, name, x + 27, ry + 5, on ? 0xFFF5F0E6 : 0xFF8E8B98);
                c.drawTextWithShadow(textRenderer, "×", x + 144, ry + 5, in(mx, my, x + 138, ry, 18, 18) ? 0xFFFF5252 : 0xFF6E6B78);
            }
            if (scrollO + n < others.size()) {
                String name = others.get(scrollO + n);
                boolean hover = in(mx, my, x + 164, ry, 148, 18);
                Draw.round(c, x + 164, ry, 148, 18, 6, hover ? 0xFF24222E : 0xFF1B1923);
                c.drawTextWithShadow(textRenderer, name, x + 172, ry + 5, 0xFFF5F0E6);
                c.drawTextWithShadow(textRenderer, "+", x + 300, ry + 5, hover ? accent : 0xFF6E6B78);
            }
        }
        if (friends.isEmpty()) c.drawTextWithShadow(textRenderer, "Пока никого", x + 16, y + 83, 0xFF55525F);
        if (others.isEmpty()) {
            String hint = !Emotes.configured() ? "Сервер синхронизации не задан"
                : client.getCurrentServerEntry() == null ? "Зайди на сервер" : "Пока никого";
            c.drawTextWithShadow(textRenderer, hint, x + 172, y + 83, 0xFF55525F);
        }
        c.drawCenteredTextWithShadow(textRenderer, "Видят друг друга только друзья, у которых есть Borsh Visual",
            width / 2, y + 210, 0xFF77747F);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left(), y = top();
        if (in(mx, my, x + 232, y + 28, 76, 18)) { add(input); return true; }
        for (int n = 0; n < ROWS; n++) {
            int ry = y + 78 + n * 20;
            if (scrollF + n < friends.size() && in(mx, my, x + 138, ry, 18, 18)) {
                String name = friends.get(scrollF + n);
                Friends.remove(name);
                Hud.notify(name + " убран из друзей");
                refreshed = 0;
                return true;
            }
            if (scrollO + n < others.size() && in(mx, my, x + 164, ry, 148, 18)) { add(others.get(scrollO + n)); return true; }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        int step = -(int) Math.signum(v);
        if (mx < width / 2.0) scrollF = Math.max(0, Math.min(Math.max(0, friends.size() - ROWS), scrollF + step));
        else scrollO = Math.max(0, Math.min(Math.max(0, others.size() - ROWS), scrollO + step));
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (input.length() < 16 && (chr >= 'a' && chr <= 'z' || chr >= 'A' && chr <= 'Z' || chr >= '0' && chr <= '9' || chr == '_')) {
            input += chr;
            error = "";
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { add(input); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean shouldPause() { return false; }
}
