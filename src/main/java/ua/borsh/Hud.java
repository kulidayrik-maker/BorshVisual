package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

public class Hud {
    public static void render(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight(), y = 6;
        if (Config.ON[15] && mc.targetedEntity instanceof net.minecraft.entity.LivingEntity t) target(c, t, w / 2 + 20, h / 2 + 12);
        if (Config.ON[0]) y = label(c, "BORSH VISUAL  ✦  1.21.4", y);
        if (Config.ON[1]) {
            var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            y = label(c, mc.getCurrentFps() + " FPS | " + (entry == null ? 0 : entry.getLatency()) + " ms", y);
        }
        if (Config.ON[3]) for (var e : mc.player.getStatusEffects()) {
            String time = e.isInfinite() ? "∞" : e.getDuration() / 1200 + ":" + String.format("%02d", e.getDuration() / 20 % 60);
            y = label(c, e.getEffectType().value().getName().getString() + " " + (e.getAmplifier() + 1) + "  " + time, y);
        }
        if (Config.ON[2]) {
            int x = w / 2 + 10;
            for (int i = 3; i >= 0; i--) {
                var s = mc.player.getInventory().armor.get(i);
                if (s.isEmpty()) continue;
                c.drawItem(s, x, h - 58);
                c.drawStackOverlay(mc.textRenderer, s, x, h - 58);
                x += 18;
            }
        }
        if (Config.ON[4]) {
            var o = mc.options;
            int x = 6, b = h - 74;
            key(c, "W", o.forwardKey, x + 22, b, 20);
            key(c, "A", o.leftKey, x, b + 22, 20);
            key(c, "S", o.backKey, x + 22, b + 22, 20);
            key(c, "D", o.rightKey, x + 44, b + 22, 20);
            key(c, "SPACE", o.jumpKey, x, b + 44, 64);
        }
        if (Config.ON[11] && mc.options.getPerspective().isFirstPerson()) {
            Draw.round(c, w / 2 - 3, h / 2 - 3, 6, 6, 3, 0xAA000000);
            Draw.round(c, w / 2 - 2, h / 2 - 2, 4, 4, 2, 0xFF000000 | Config.color());
        }
    }

    private static float bar = 1f;

    private static void target(DrawContext c, net.minecraft.entity.LivingEntity t, int x, int y) {
        var tr = MinecraftClient.getInstance().textRenderer;
        int accent = 0xFF000000 | Config.color();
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
