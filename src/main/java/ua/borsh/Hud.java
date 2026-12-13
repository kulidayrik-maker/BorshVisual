package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

public class Hud {
    public static void render(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight(), y = 6;
        toasts(c, w, h);
        if (Config.ON[15] && mc.targetedEntity instanceof net.minecraft.entity.LivingEntity t) target(c, t, w / 2 + 20 + Config.POS[2][0], h / 2 + 12 + Config.POS[2][1]);
        c.getMatrices().push();
        c.getMatrices().translate(Config.POS[0][0], Config.POS[0][1], 0);
        if (Config.ON[0]) y = label(c, "BORSH VISUAL  ✦  1.21.4", y);
        if (Config.ON[1]) {
            var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            y = label(c, mc.getCurrentFps() + " FPS | " + (entry == null ? 0 : entry.getLatency()) + " ms", y);
        }
        if (Config.ON[3]) for (var e : mc.player.getStatusEffects()) {
            if (!e.shouldShowIcon()) continue;
            String time = e.isInfinite() ? "∞" : e.getDuration() / 1200 + ":" + String.format("%02d", e.getDuration() / 20 % 60);
            y = label(c, e.getEffectType().value().getName().getString() + " " + (e.getAmplifier() + 1) + "  " + time, y);
        }
        if (Config.ON[18]) y = label(c, Config.ON[30] ? "XYZ скрыто" : String.format("XYZ %d %d %d  %s", mc.player.getBlockX(), mc.player.getBlockY(),
            mc.player.getBlockZ(), mc.player.getHorizontalFacing().asString()), y);
        if (Config.ON[29]) {
            int totems = 0;
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                var st = mc.player.getInventory().getStack(i);
                if (st.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) totems += st.getCount();
            }
            y = label(c, "Тотемы: " + totems, y);
        }
        long now = System.currentTimeMillis();
        boolean down = mc.currentScreen == null
            && org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), 0) == 1;
        if (down && !wasDown) clicks.add(now);
        wasDown = down;
        clicks.removeIf(t -> now - t > 1000);
        if (Config.ON[20]) y = label(c, clicks.size() + " CPS", y);
        if (Config.ON[21]) {
            long s = (now - START) / 1000;
            y = label(c, String.format("%tR  |  в игре %d:%02d:%02d", now, s / 3600, s / 60 % 60, s % 60), y);
        }
        if (Config.ON[22]) y = label(c, String.format("%.1f бл/с",
            Math.hypot(mc.player.getX() - mc.player.prevX, mc.player.getZ() - mc.player.prevZ) * 20), y);
        c.getMatrices().pop();
        if (Config.ON[23] && mc.player.getHealth() <= 4 + Config.VAL[23] * 12) {
            int a = (int) (90 + Math.sin(now / 150.0) * 40) << 24 | 0xC01030;
            c.fillGradient(0, 0, w, 40, a, 0x00C01030);
            c.fillGradient(0, h - 40, w, h, 0x00C01030, a);
        }
        if (Config.ON[2]) {
            int x = w / 2 + 10 + Config.POS[3][0], ay = h - 58 + Config.POS[3][1];
            for (int i = 3; i >= 0; i--) {
                var s = mc.player.getInventory().armor.get(i);
                if (s.isEmpty()) continue;
                c.drawItem(s, x, ay);
                c.drawStackOverlay(mc.textRenderer, s, x, ay);
                x += 18;
            }
        }
        if (Config.ON[4]) {
            var o = mc.options;
            int x = 6 + Config.POS[1][0], b = h - 74 + Config.POS[1][1];
            key(c, "W", o.forwardKey, x + 22, b, 20);
            key(c, "A", o.leftKey, x, b + 22, 20);
            key(c, "S", o.backKey, x + 22, b + 22, 20);
            key(c, "D", o.rightKey, x + 44, b + 22, 20);
            key(c, "SPACE", o.jumpKey, x, b + 44, 64);
        }
        if (Config.ON[11] && mc.options.getPerspective().isFirstPerson()) {
                        int s = 1 + (int) (Config.VAL[11] * 3);
            c.fill(w / 2 - s, h / 2 - s, w / 2 + s, h / 2 + s, 0xFF000000 | Config.color(11));
        }
    }

    private static float bar = 1f;
    private static final long START = System.currentTimeMillis();
    private static final java.util.List<Long> clicks = new java.util.ArrayList<>();
    private static boolean wasDown;
    private static String toast = "";
    private static long toastAt;

    public static void notify(String text) { toast = text; toastAt = System.currentTimeMillis(); }

    private static void toasts(DrawContext c, int w, int h) {
        long age = System.currentTimeMillis() - toastAt;
        if (!Config.ON[19] || age > 2000) return;
        var tr = MinecraftClient.getInstance().textRenderer;
        int tw = tr.getWidth(toast) + 20;
        int slide = (int) (Math.max(0, 1 - Math.min(age, 2000 - age) / 200f) * (tw + 8));
        Draw.round(c, w - tw - 6 + slide, h - 30, tw, 20, 7, 0xF0121016);
        c.fill(w - tw - 2 + slide, h - 25, w - tw + slide, h - 15, 0xFF000000 | Config.color());
        c.drawTextWithShadow(tr, toast, w - tw + 6 + slide, h - 24, 0xFFF5F0E6);
    }

    private static void target(DrawContext c, net.minecraft.entity.LivingEntity t, int x, int y) {
        var tr = MinecraftClient.getInstance().textRenderer;
        int accent = 0xFF000000 | Config.color(15);
        bar += (Math.min(1f, t.getHealth() / t.getMaxHealth()) - bar) * 0.12f;
        Draw.round(c, x - 1, y - 1, 132, 38, 8, accent);
        Draw.round(c, x, y, 130, 36, 7, 0xF0121016);
        c.drawTextWithShadow(tr, tr.trimToWidth(t.getName().getString(), 114), x + 8, y + 7, 0xFFF5F0E6);
        c.drawTextWithShadow(tr, String.format("%.1f HP", t.getHealth()), x + 8, y + 18, 0xFF9A9AA5);
        Draw.round(c, x + 8, y + 29, 114, 4, 2, 0xFF2A2A32);
        Draw.round(c, x + 8, y + 29, Math.max(4, (int) (114 * bar)), 4, 2, Draw.mix(accent, 0xFF5FBF4A, bar));
    }

    private static int label(DrawContext c, String text, int y) {
        var tr = MinecraftClient.getInstance().textRenderer;
        Draw.round(c, 6, y, tr.getWidth(text) + 14, 16, 5, 0xB0101014);
        c.fill(8, y + 4, 10, y + 12, 0xFF000000 | Config.color());
        int x = 14;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            float k = (float) (Math.sin(System.currentTimeMillis() / 350.0 - i * 0.45) + 1) / 2;
            c.drawTextWithShadow(tr, ch, x, y + 4, Draw.mix(0xFFF5F0E6, 0xFF000000 | Config.color(), k));
            x += tr.getWidth(ch);
        }
        return y + 19;
    }

    private static void key(DrawContext c, String t, KeyBinding k, int x, int y, int w) {
        Draw.round(c, x, y, w, 20, 4, k.isPressed() ? 0xE0000000 | Config.color() : 0x90101014);
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, t, x + w / 2, y + 6, 0xFFFFFFFF);
    }
}
