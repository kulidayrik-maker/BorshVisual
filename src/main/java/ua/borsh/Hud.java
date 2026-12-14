package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

public class Hud {
    public static final class Notification {
        public final String title, message;
        public final long createdAt;
        private Notification(String title, String message, long createdAt) {
            this.title = title; this.message = message; this.createdAt = createdAt;
        }
    }

    private static final Deque<Notification> HISTORY = new ArrayDeque<>();
    private static final Deque<Notification> TOASTS = new ArrayDeque<>();
    private static final int MAX_HISTORY = 30;

    /** Совместимость со старыми вызовами Hud.notify("текст"). */
    public static void notify(String text) { notify("BORSH VISUAL", text); }

    public static synchronized void notify(String title, String message) {
        long now = System.currentTimeMillis();
        Notification n = new Notification(title == null ? "BORSH VISUAL" : title,
            message == null ? "" : message, now);
        HISTORY.addFirst(n);
        while (HISTORY.size() > MAX_HISTORY) HISTORY.removeLast();
        TOASTS.addFirst(n);
        while (TOASTS.size() > 5) TOASTS.removeLast();
    }

    public static synchronized List<Notification> notifications() { return new ArrayList<>(HISTORY); }
    public static synchronized void clearNotifications() { HISTORY.clear(); TOASTS.clear(); }

    public static void render(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight(), y = 6;
        toasts(c, w, h);
        drawHitMarker(c, w, h, now());
        drawDamageFlash(c, w, h, now());
        if (Config.ON[15]) target(c, mc, w / 2 + 20 + Config.POS[2][0], h / 2 + 12 + Config.POS[2][1]);
        c.getMatrices().push();
        c.getMatrices().translate(Config.POS[0][0], Config.POS[0][1], 0);
        if (Config.ON[0]) y = label(c, "BORSH VISUAL  ✦  1.21.4", y);
        if (Config.ON[1]) {
            var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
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
                var stack = mc.player.getInventory().armor.get(i);
                if (stack.isEmpty()) continue;
                c.drawItem(stack, x, ay);
                c.drawStackOverlay(mc.textRenderer, stack, x, ay);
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

    private static final long START = System.currentTimeMillis();
    private static final List<Long> clicks = new ArrayList<>();
    private static boolean wasDown;
    private static long hitMarkerAt, damageFlashAt;
    public static void hitMarker() { hitMarkerAt = System.currentTimeMillis(); }
    public static void damageFlash() { damageFlashAt = System.currentTimeMillis(); }


    private static void toasts(DrawContext c, int w, int h) {
        if (!Config.ON[19]) return;
        long now = System.currentTimeMillis();
        synchronized (Hud.class) {
            TOASTS.removeIf(n -> now - n.createdAt > 4200);
            int index = 0;
            for (Notification n : TOASTS) {
                if (index >= 3) break;
                long age = now - n.createdAt;
                float in = Math.min(1f, age / 180f);
                float out = Math.min(1f, Math.max(0f, (4200 - age) / 250f));
                float alpha = Math.min(in, out);
                int boxW = Math.min(250, Math.max(150, MinecraftClient.getInstance().textRenderer.getWidth(n.title) + 26));
                int x = w - boxW - 8 + (int) ((1f - in) * (boxW + 12));
                int y = h - 12 - (index + 1) * 42;
                int bg = withAlpha(0x121019, alpha * 0.96f);
                int accent = withAlpha(Config.color(), alpha);
                Draw.round(c, x, y, boxW, 36, 7, bg);
                Draw.round(c, x, y + 6, 3, 24, 2, accent);
                var tr = MinecraftClient.getInstance().textRenderer;
                c.drawTextWithShadow(tr, tr.trimToWidth(n.title, boxW - 25), x + 10, y + 6, withAlpha(0xF5F0E6, alpha));
                c.drawTextWithShadow(tr, tr.trimToWidth(n.message, boxW - 25), x + 10, y + 20, withAlpha(0xA6A1B2, alpha));
                index++;
            }
        }
    }

    private static int withAlpha(int rgb, float alpha) {
        return (Math.max(0, Math.min(255, (int) (alpha * 255))) << 24) | (rgb & 0xFFFFFF);
    }

    // Target HUD with short target memory, smooth entrance/exit and health animation.
    private static LivingEntity rememberedTarget;
    private static UUID rememberedId;
    private static long targetSeenAt, targetDamageAt;
    private static float targetVisibility, targetHealthBar = 1f, targetActualHealth = -1f;

    private static long now() { return System.currentTimeMillis(); }

    private static void drawHitMarker(DrawContext c, int w, int h, long now) {
        if (!Config.ON[31] || hitMarkerAt == 0) return;
        long age = now - hitMarkerAt;
        if (age > 360) { hitMarkerAt = 0; return; }
        float a = 1f - age / 360f;
        int size = 3 + (int)(Config.VAL[31] * 5);
        int color = withAlpha(Config.color(31), a);
        int cx = w / 2, cy = h / 2;
        int gap = 4 + (int)(age / 45);
        c.fill(cx-gap-size, cy-gap-size, cx-gap, cy-gap+2, color);
        c.fill(cx+gap, cy-gap-size, cx+gap+size, cy-gap+2, color);
        c.fill(cx-gap-size, cy+gap, cx-gap, cy+gap+2, color);
        c.fill(cx+gap, cy+gap, cx+gap+size, cy+gap+2, color);
    }

    private static void drawDamageFlash(DrawContext c, int w, int h, long now) {
        if (!Config.ON[32] || damageFlashAt == 0) return;
        long age = now - damageFlashAt;
        if (age > 420) { damageFlashAt = 0; return; }
        float fade = 1f - age / 420f;
        int alpha = Math.max(0, Math.min(115, (int)(fade * (35 + Config.VAL[32] * 80))));
        int color = (alpha << 24) | 0xD51F35;
        c.fill(0, 0, w, 5, color);
        c.fill(0, h - 5, w, h, color);
        c.fill(0, 0, 5, h, color);
        c.fill(w - 5, 0, w, h, color);
    }

    private static void target(DrawContext c, MinecraftClient mc, int x, int y) {
        long now = System.currentTimeMillis();
        LivingEntity aimed = mc.targetedEntity instanceof LivingEntity living && living.isAlive() ? living : null;
        if (aimed != null) {
            if (rememberedId == null || !rememberedId.equals(aimed.getUuid())) {
                rememberedTarget = aimed;
                rememberedId = aimed.getUuid();
                targetActualHealth = aimed.getHealth() + aimed.getAbsorptionAmount();
                targetHealthBar = Math.max(0f, targetActualHealth / Math.max(1f, aimed.getMaxHealth() + aimed.getAbsorptionAmount()));
                targetDamageAt = 0;
            } else {
                float current = aimed.getHealth() + aimed.getAbsorptionAmount();
                if (targetActualHealth >= 0 && current < targetActualHealth - 0.01f) targetDamageAt = now;
                targetActualHealth = current;
                rememberedTarget = aimed;
            }
            targetSeenAt = now;
        }
        boolean retain = rememberedTarget != null && rememberedTarget.isAlive() && now - targetSeenAt <= 1150;
        float smooth = 0.08f + Config.VAL[15] * 0.22f;
        targetVisibility += ((retain ? 1f : 0f) - targetVisibility) * (retain ? 0.28f : 0.16f);
        if (targetVisibility < 0.015f) { targetVisibility = 0f; if (!retain) { rememberedTarget = null; rememberedId = null; targetActualHealth = -1f; } }
        if (targetVisibility <= 0f || rememberedTarget == null) return;

        LivingEntity t = rememberedTarget;
        float max = Math.max(1f, t.getMaxHealth() + t.getAbsorptionAmount());
        float health = Math.max(0f, Math.min(1f, (t.getHealth() + t.getAbsorptionAmount()) / max));
        targetHealthBar += (health - targetHealthBar) * smooth;
        float slide = (1f - targetVisibility) * 14f;
        int alpha = Math.max(0, Math.min(255, (int) (targetVisibility * 245)));
        int accent = withAlpha(Config.color(15), targetVisibility);
        int bx = x + (int) slide, by = y;
        int panelW = 158, panelH = 48;
        Draw.round(c, bx - 1, by - 1, panelW + 2, panelH + 2, 9, accent);
        Draw.round(c, bx, by, panelW, panelH, 8, withAlpha(0x121019, targetVisibility * 0.97f));

        var tr = mc.textRenderer;
        String name = tr.trimToWidth(t.getName().getString(), 115);
        c.drawTextWithShadow(tr, name, bx + 9, by + 7, withAlpha(0xF5F0E6, targetVisibility));
        String type = t instanceof PlayerEntity ? "Игрок" : t.getType().getName().getString();
        c.drawTextWithShadow(tr, tr.trimToWidth(type, 92), bx + 9, by + 20, withAlpha(0x9692A3, targetVisibility));
        String hp = String.format(java.util.Locale.ROOT, "%.1f / %.0f HP", t.getHealth(), t.getMaxHealth());
        c.drawTextWithShadow(tr, hp, bx + 9, by + 33, withAlpha(0xF5F0E6, targetVisibility));

        int barX = bx + 91, barY = by + 34, barW = 56;
        Draw.round(c, barX, barY, barW, 5, 2, withAlpha(0x35323E, targetVisibility));
        int healthColor = health > 0.55f ? 0xFF5FBF4A : health > 0.25f ? 0xFFFFB74D : 0xFFFF5252;
        int fill = Math.max(0, Math.min(barW, (int) (barW * targetHealthBar)));
        if (fill > 0) Draw.round(c, barX, barY, fill, 5, 2, withAlpha(healthColor, targetVisibility));

        if (t instanceof PlayerEntity player) {
            var held = player.getMainHandStack();
            if (!held.isEmpty()) {
                c.drawItem(held, bx + 133, by + 7);
                c.drawStackOverlay(tr, held, bx + 133, by + 7);
            }
        }
        if (targetDamageAt != 0 && now - targetDamageAt < 220) {
            float pulse = 1f - (now - targetDamageAt) / 220f;
            c.fill(bx, by, bx + panelW, by + 2, withAlpha(0xFFFF5252, pulse * targetVisibility));
        }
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
