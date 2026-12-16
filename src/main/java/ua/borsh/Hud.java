package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.item.ItemStack;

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
        if (!Config.ON[80]) toasts(c, w, h);
        if (Config.ON[80]) {
            drawIsland(c, mc, w);
            MediaHud.render(c, mc, w);
        }
        // Max-FPS mode keeps the compact status/media island but avoids the extra
        // per-frame text, inventory, target and graph overlays from Borsh.
        if (!PerformanceOptimizer.allowExtraHud()) return;
        sampleGraphs(mc);
        if (Config.ON[59]) drawCompass(c, mc, w);
        int graphTop = Config.ON[80] ? 74 : (Config.ON[59] ? 42 : 8);
        if (Config.ON[62]) drawGraph(c, w - 112, graphTop, 104, 27, fpsSamples, 240f, "FPS " + mc.getCurrentFps(), Config.color(62));
        if (Config.ON[63]) drawGraph(c, w - 112, graphTop + 31, 104, 27, pingSamples, 180f, "PING " + currentPing(mc) + " ms", Config.color(63));
        if (Config.ON[60]) drawArmorDurability(c, mc, w, h);
        if (Config.ON[94]) drawArrowNametags(c, mc, w);
        if (Config.ON[97]) drawFallDamage(c, mc, w, h);
        if (Config.ON[98]) drawSaturation(c, mc, w, h);
        if (Config.ON[99]) drawUseProgress(c, mc, w, h);
        if (Config.ON[102]) drawMaceHelper(c, mc, w, h);
        if (Config.ON[105]) drawHitRange(c, mc, w, h);
        if (Config.ON[61]) drawCooldown(c, mc, w, h);
        if (Config.ON[65]) drawBlockInfo(c, mc, w, h);
        if (Config.ON[66]) drawHeldItem(c, mc, w, h);
        if (Config.ON[67]) indicator(c, w - 82, 73, "SPRINT", mc.player.isSprinting());
        if (Config.ON[68]) indicator(c, w - 82, 95, "SNEAK", mc.player.isSneaking());
        if (Config.ON[64]) drawCrosshair(c, mc, w, h);
        if (Config.ON[87]) drawHotbarAnim(c, mc, w, h);
        if (Config.ON[89]) drawInventoryHud(c, mc, w, h);
        if (Config.ON[90]) drawTotemBar(c, mc, w, h);
        if (Config.ON[91]) drawTntTimer(c, mc, w, h);
        if (Config.ON[92]) drawHitCounter(c, mc, w, h);
        drawHitMarker(c, w, h, now());
        drawDamageFlash(c, w, h, now());
        if (Config.ON[15]) target(c, mc, w / 2 + 20 + Config.POS[2][0], h / 2 + 12 + Config.POS[2][1]);
        // The former top-left watermark/status text is intentionally retired.
        // The centered top island replaces both so the HUD matches the new layout.
        c.getMatrices().push();
        c.getMatrices().translate(Config.POS[0][0], Config.POS[0][1], 0);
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
        if (Config.ON[11] && !Config.ON[64] && mc.options.getPerspective().isFirstPerson()) {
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
                int bg = withAlpha(0x191010, alpha * 0.96f);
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


    private static final float[] fpsSamples = new float[44];
    private static final float[] pingSamples = new float[44];
    private static int graphCursor;
    private static long lastGraphSample;

    private static float islandW = 120f;
    public static final int[] ISLAND = new int[4];

    /** Top-center status capsule matching the compact reference layout. */
    private static void drawIsland(DrawContext c, MinecraftClient mc, int w) {
        var tr = mc.textRenderer;
        int iw = Math.min(330, Math.max(244, w - 24));
        int ih = 24, ix = (w - iw) / 2, iy = 5;
        ISLAND[0] = ix; ISLAND[1] = iy; ISLAND[2] = iw; ISLAND[3] = ih;
        int accent = 0xFF000000 | Config.color(80);
        Draw.round(c, ix, iy, iw, ih, 12, 0xE90A080B);
        Draw.round(c, ix + 1, iy + 1, iw - 2, ih - 2, 11, 0xB719151B);
        // Small animated pulse mark at the left, deliberately low contrast.
        int mid = iy + 12;
        int wave = (int)(Math.sin(now() * .012) * 2.0);
        c.fill(ix + 11, mid - 1 - wave, ix + 13, mid + 2 + wave, accent);
        c.fill(ix + 15, mid - 4, ix + 17, mid + 5, 0xFF9D8FA8);
        if (mc.player instanceof net.minecraft.client.network.AbstractClientPlayerEntity ap) {
            net.minecraft.client.gui.PlayerSkinDrawer.draw(c, ap.getSkinTextures(), ix + 24, iy + 4, 16);
        } else {
            Draw.round(c, ix + 24, iy + 4, 16, 16, 5, 0xFF55444C);
        }
        String nick = mc.player.getName().getString();
        String ping = currentPing(mc) + " ms";
        String fps = mc.getCurrentFps() + " FPS";
        int right = ix + iw - 10;
        int fpsW = tr.getWidth(fps), pingW = tr.getWidth(ping);
        c.drawTextWithShadow(tr, fps, right - fpsW, iy + 8, 0xFFD8D2DF);
        right -= fpsW + 12;
        c.drawTextWithShadow(tr, ping, right - pingW, iy + 8, 0xFFB8AFBF);
        right -= pingW + 13;
        c.drawTextWithShadow(tr, tr.trimToWidth(nick, Math.max(24, right - (ix + 46))), ix + 46, iy + 8, 0xFFF4EFF8);
    }

    /** Animations: smooth glowing selector that slides between hotbar slots. */
    private static void drawHotbarAnim(DrawContext c, MinecraftClient mc, int w, int h) {
        float target = w / 2f - 91 + mc.player.getInventory().selectedSlot * 20;
        if (hotbarX < 0) hotbarX = target;
        hotbarX += (target - hotbarX) * (0.15f + Config.VAL[87] * 0.4f);
        int x = Math.round(hotbarX), y = h - 22, col = 0xFF000000 | Config.color(87);
        Draw.round(c, x - 3, y - 3, 26, 26, 6, 0x33000000 | (col & 0xFFFFFF));
        c.fill(x - 1, y - 1, x + 21, y, col);
        c.fill(x - 1, y + 20, x + 21, y + 21, col);
        c.fill(x - 1, y, x, y + 20, col);
        c.fill(x + 20, y, x + 21, y + 20, col);
    }

    private static int currentPing(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry == null ? 0 : Math.max(0, entry.getLatency());
    }

    private static void sampleGraphs(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (now - lastGraphSample < 250) return;
        lastGraphSample = now;
        fpsSamples[graphCursor] = Math.max(0, mc.getCurrentFps());
        pingSamples[graphCursor] = currentPing(mc);
        graphCursor = (graphCursor + 1) % fpsSamples.length;
    }

    private static void drawGraph(DrawContext c, int x, int y, int w, int h, float[] values, float max, String label, int rgb) {
        Draw.round(c, x, y, w, h, 6, 0xC9180F0F);
        c.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, label, x + 5, y + 3, 0xFFF0ECF8);
        int base = y + h - 4, graphH = h - 15, barW = 2, gap = 1;
        for (int i = 0; i < values.length; i++) {
            int index = (graphCursor + i) % values.length;
            int bh = Math.max(1, Math.min(graphH, (int) (values[index] / Math.max(1f, max) * graphH)));
            int bx = x + 5 + i * (barW + gap);
            if (bx + barW > x + w - 3) break;
            c.fill(bx, base - bh, bx + barW, base, 0xFF000000 | rgb);
        }
    }

    private static void drawCompass(DrawContext c, MinecraftClient mc, int w) {
        int panelW = 144 + (int) (Config.VAL[59] * 76);
        int x = w / 2 - panelW / 2, y = Config.ON[80] ? 74 : 8;
        Draw.round(c, x, y, panelW, 29, 7, 0xC9180F0F);
        Draw.round(c, w / 2 - 1, y + 3, 2, 22, 1, 0xFF000000 | Config.color(59));
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        float[] bearings = {0, 45, 90, 135, 180, -135, -90, -45};
        float yaw = mc.player.getYaw();
        for (int i = 0; i < dirs.length; i++) {
            float delta = ((bearings[i] - yaw + 540f) % 360f) - 180f;
            if (Math.abs(delta) > 105f) continue;
            int dx = w / 2 + (int) (delta * (panelW / 2f - 9f) / 105f);
            boolean center = Math.abs(delta) < 22.5f;
            c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, dirs[i], dx, y + 10,
                center ? (0xFF000000 | Config.color(59)) : 0xFFAAA5B5);
            c.fill(dx, y + 5, dx + 1, y + 8, center ? (0xFF000000 | Config.color(59)) : 0xFF6E5D5E);
        }
    }


    /** Compact 27-slot inventory panel inspired by Pulse HUD; uses the vanilla item renderer. */
    private static void drawInventoryHud(DrawContext c, MinecraftClient mc, int w, int h) {
        if (mc.player == null) return;
        final int cell = 18, gap = 2, cols = 9, rows = 3;
        final int panelW = cols * cell + (cols - 1) * gap + 14;
        final int panelH = rows * cell + (rows - 1) * gap + 30;
        final int x = Math.max(6, w - panelW - 8), y = Math.max(6, h / 2 - panelH / 2);
        Draw.round(c, x, y, panelW, panelH, 8, 0xD9180F10);
        Draw.round(c, x + 8, y + 7, 24, 2, 1, 0xFFFF5962);
        c.drawTextWithShadow(mc.textRenderer, "INVENTORY", x + 8, y + 13, 0xFFF4EEEE);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int slot = 9 + row * cols + col;
                int sx = x + 7 + col * (cell + gap), sy = y + 25 + row * (cell + gap);
                Draw.round(c, sx, sy, cell, cell, 3, 0xB52A2021);
                var stack = mc.player.getInventory().getStack(slot);
                if (!stack.isEmpty()) {
                    c.drawItem(stack, sx + 1, sy + 1);
                    c.drawStackOverlay(mc.textRenderer, stack, sx + 1, sy + 1);
                }
            }
        }
    }


    /** Pulse-inspired totem counter bar using vanilla item rendering. */
    private static void drawTotemBar(DrawContext c, MinecraftClient mc, int w, int h) {
        if (mc.player == null) return;
        int count = 0;
        // Count the 36 main inventory slots, then offhand separately (PlayerInventory's
        // combined list can already include offhand in this Minecraft version).
        for (int i = 0; i < 36; i++) {
            var stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) count += stack.getCount();
        }
        var off = mc.player.getOffHandStack();
        if (off.isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) count += off.getCount();
        int boxW = 48, boxH = 26, x = w - boxW - 8, y = h - 112;
        Draw.round(c, x, y, boxW, boxH, 6, 0xD9180F10);
        if (count > 0) {
            var icon = new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING);
            c.drawItem(icon, x + 4, y + 4);
        }
        c.drawTextWithShadow(mc.textRenderer, "x" + count, x + 24, y + 9, count > 0 ? 0xFFFFB8BA : 0xFF998889);
    }

    private static void drawTntTimer(DrawContext c, MinecraftClient mc, int w, int h) {
        if (mc.player == null || mc.world == null) return;
        int minFuse = Integer.MAX_VALUE, count = 0;
        var area = mc.player.getBoundingBox().expand(8.0);
        for (var tnt : mc.world.getEntitiesByClass(net.minecraft.entity.TntEntity.class, area, net.minecraft.entity.TntEntity::isAlive)) {
            if (mc.player.squaredDistanceTo(tnt) > 64.0) continue;
            count++;
            minFuse = Math.min(minFuse, tnt.getFuse());
        }
        if (count == 0) return;
        float seconds = Math.max(0, minFuse) / 20.0f;
        int x = w / 2 - 54, y = 52;
        int pulse = (int) (18 + 10 * (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 95.0)));
        Draw.round(c, x, y, 108, 27, 7, 0xD9180F10);
        c.drawItem(new net.minecraft.item.ItemStack(net.minecraft.item.Items.TNT), x + 5, y + 5);
        String timer = String.format(java.util.Locale.ROOT, "%.1f s", seconds) + (count > 1 ? "  x" + count : "");
        c.drawTextWithShadow(mc.textRenderer, timer, x + 27, y + 9, 0xFFFF0000 | (pulse << 8) | 0x55);
    }

    private static java.util.UUID hitCounterTarget;
    private static int hitCounter;
    private static long hitCounterAt;

    public static void registerHit(net.minecraft.entity.Entity target) {
        if (!(target instanceof net.minecraft.entity.LivingEntity living) || !living.isAlive()) return;
        long now = System.currentTimeMillis();
        java.util.UUID id = living.getUuid();
        if (id.equals(hitCounterTarget) && now - hitCounterAt <= 4000L) hitCounter++;
        else { hitCounterTarget = id; hitCounter = 1; }
        hitCounterAt = now;
    }

    private static void drawHitCounter(DrawContext c, MinecraftClient mc, int w, int h) {
        if (hitCounter <= 0) return;
        long age = System.currentTimeMillis() - hitCounterAt;
        if (age > 1800L) { hitCounter = 0; hitCounterTarget = null; return; }
        float alpha = Math.max(0.0f, 1.0f - age / 1800.0f);
        int color = withAlpha(Config.color(92), alpha);
        String label = "HIT  x" + hitCounter;
        int textW = mc.textRenderer.getWidth(label);
        int x = w / 2 - textW / 2 - 12, y = h / 2 + 34;
        Draw.round(c, x, y, textW + 24, 21, 7, withAlpha(0xFF170E0F, alpha * .92f));
        c.drawCenteredTextWithShadow(mc.textRenderer, label, w / 2, y + 7, color);
    }

    private static void drawArmorDurability(DrawContext c, MinecraftClient mc, int w, int h) {
        int x = w - 102, y = h - 34;
        Draw.round(c, x - 4, y - 4, 100, 31, 6, 0xB9180F0F);
        for (int i = 0; i < 4; i++) {
            ItemStack stack = mc.player.getInventory().armor.get(3 - i);
            int sx = x + i * 23;
            if (stack.isEmpty()) continue;
            c.drawItem(stack, sx, y - 1);
            if (stack.isDamageable()) {
                float left = Math.max(0f, (stack.getMaxDamage() - stack.getDamage()) / (float) stack.getMaxDamage());
                int color = Config.ON[93] ? (0xFF000000 | Config.color(93))
                    : left > .55f ? 0xFF5FBF4A : left > .25f ? 0xFFFFB74D : 0xFFFF5252;
                Draw.round(c, sx + 1, y + 19, 17, 3, 1, 0xFF423536);
                if (left > 0) Draw.round(c, sx + 1, y + 19, Math.max(1, (int) (17 * left)), 3, 1, color);
            }
        }
    }

    private static void drawArrowNametags(DrawContext c, MinecraftClient mc, int w) {
        if (mc.world == null || mc.player == null) return;
        var projectiles = mc.world.getEntitiesByClass(net.minecraft.entity.projectile.PersistentProjectileEntity.class,
            mc.player.getBoundingBox().expand(24.0), e -> e.isAlive());
        int shown = 0, y = 40;
        for (var projectile : projectiles) {
            if (shown >= 4) break;
            double distance = Math.sqrt(mc.player.squaredDistanceTo(projectile));
            String text = "ARROW  " + String.format(java.util.Locale.ROOT, "%.1fm", distance);
            int tw = mc.textRenderer.getWidth(text);
            int x = w - tw - 18;
            Draw.round(c, x - 5, y - 3, tw + 10, 15, 5, 0xB9161119);
            c.drawTextWithShadow(mc.textRenderer, text, x, y, 0xFFFFD6A0);
            y += 18; shown++;
        }
    }

    private static void drawFallDamage(DrawContext c, MinecraftClient mc, int w, int h) {
        var p = mc.player;
        if (p.isOnGround() || p.getVelocity().y >= 0.0 || p.fallDistance < 1.0f) return;
        float predicted = Math.max(0.0f, p.fallDistance - 3.0f);
        String msg = "FALL  " + String.format(java.util.Locale.ROOT, "%.1f", p.fallDistance)
            + "m  ·  ~" + Math.max(0, (int)Math.ceil(predicted)) + " dmg";
        int tw = mc.textRenderer.getWidth(msg);
        Draw.round(c, w / 2 - tw / 2 - 9, h / 2 + 38, tw + 18, 19, 7, 0xD51A1013);
        c.drawCenteredTextWithShadow(mc.textRenderer, msg, w / 2, h / 2 + 44, 0xFFFFB6A0);
    }

    private static void drawSaturation(DrawContext c, MinecraftClient mc, int w, int h) {
        float saturation = mc.player.getHungerManager().getSaturationLevel();
        String text = "SAT " + String.format(java.util.Locale.ROOT, "%.1f", saturation);
        int x = 8, y = h - 48;
        Draw.round(c, x, y, mc.textRenderer.getWidth(text) + 16, 18, 6, 0xB9161119);
        c.drawTextWithShadow(mc.textRenderer, text, x + 8, y + 5, 0xFFFFD58E);
    }

    private static void drawUseProgress(DrawContext c, MinecraftClient mc, int w, int h) {
        var p = mc.player;
        if (!p.isUsingItem()) return;
        ItemStack stack = p.getActiveItem();
        int max = Math.max(1, stack.getMaxUseTime(p));
        float progress = Math.max(0f, Math.min(1f, (float)p.getItemUseTime() / max));
        int bw = 92, x = w / 2 - bw / 2, y = h / 2 + 58;
        Draw.round(c, x, y, bw, 8, 4, 0xCC18141A);
        Draw.round(c, x, y, Math.max(2, (int)(bw * progress)), 8, 4, 0xFF000000 | Config.color(99));
        c.drawCenteredTextWithShadow(mc.textRenderer, stack.getName().getString(), w / 2, y - 12, 0xFFEDE7F2);
    }

    private static void drawHitRange(DrawContext c, MinecraftClient mc, int w, int h) {
        var target = mc.targetedEntity;
        if (target == null || !target.isAlive()) return;
        double distance = Math.sqrt(mc.player.squaredDistanceTo(target));
        double limit = 2.5 + Config.VAL[105] * 5.0;
        String label = String.format(java.util.Locale.ROOT, "HIT RANGE  %.1fm / %.1fm", distance, limit);
        int tw = mc.textRenderer.getWidth(label);
        int x = w / 2 - tw / 2, y = h / 2 + 88;
        Draw.round(c, x - 8, y - 3, tw + 16, 18, 7, 0xD51A1013);
        c.drawCenteredTextWithShadow(mc.textRenderer, label, w / 2, y + 2,
            distance <= limit ? 0xFF91E5A8 : 0xFFFFB0A3);
    }

    private static void drawMaceHelper(DrawContext c, MinecraftClient mc, int w, int h) {
        if (!mc.player.getMainHandStack().isOf(net.minecraft.item.Items.MACE)) return;
        String status = mc.player.isOnGround() ? "MACE  ·  jump to build fall distance"
            : "MACE  ·  " + String.format(java.util.Locale.ROOT, "%.1fm", mc.player.fallDistance);
        int tw = mc.textRenderer.getWidth(status);
        Draw.round(c, w / 2 - tw / 2 - 8, h / 2 + 74, tw + 16, 18, 6, 0xD51A1013);
        c.drawCenteredTextWithShadow(mc.textRenderer, status, w / 2, h / 2 + 79, 0xFFFFD68F);
    }

    private static void drawCooldown(DrawContext c, MinecraftClient mc, int w, int h) {
        float progress = Math.max(0f, Math.min(1f, mc.player.getAttackCooldownProgress(0f)));
        int barW = 72 + (int) (Config.VAL[61] * 72);
        int x = w / 2 - barW / 2, y = h - 14;
        Draw.round(c, x, y, barW, 7, 3, 0xC9382C2D);
        if (progress > 0) Draw.round(c, x, y, Math.max(2, (int) (barW * progress)), 7, 3, 0xFF000000 | Config.color(61));
        c.drawCenteredTextWithShadow(mc.textRenderer, "ATTACK " + Math.round(progress * 100) + "%", w / 2, y - 11, 0xFFE7E2F2);
    }

    private static float crossGap = 3f;
    private static float hotbarX = -1f;

    private static void drawCrosshair(DrawContext c, MinecraftClient mc, int w, int h) {
        if (!mc.options.getPerspective().isFirstPerson()) return;
        int cx = w / 2, cy = h / 2;
        float attack = mc.player.getAttackCooldownProgress(0f);
        double speed = Math.hypot(mc.player.getX() - mc.player.prevX, mc.player.getZ() - mc.player.prevZ);
        float targetGap = 3 + attack * (2 + Config.VAL[64] * 5) + (float) Math.min(3.0, speed * 9) + (mc.player.isOnGround() ? 0 : 2);
        crossGap += (targetGap - crossGap) * 0.25f;
        int gap = Math.round(crossGap);
        int len = 4 + (int) (Config.VAL[64] * 8);
        int color = mc.targetedEntity != null ? 0xFFFF626E : (0xFF000000 | Config.color(64));
        int edge = 0xAA0E0808;
        c.fill(cx - gap - len - 1, cy - 1, cx - gap + 1, cy + 2, edge);
        c.fill(cx + gap - 1, cy - 1, cx + gap + len + 1, cy + 2, edge);
        c.fill(cx - 1, cy - gap - len - 1, cx + 2, cy - gap + 1, edge);
        c.fill(cx - 1, cy + gap - 1, cx + 2, cy + gap + len + 1, edge);
        c.fill(cx - gap - len, cy, cx - gap, cy + 1, color);
        c.fill(cx + gap, cy, cx + gap + len, cy + 1, color);
        c.fill(cx, cy - gap - len, cx + 1, cy - gap, color);
        c.fill(cx, cy + gap, cx + 1, cy + gap + len, color);
        c.fill(cx - 2, cy - 2, cx + 3, cy + 3, edge);
        c.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFEFEAF7);
    }

    private static void drawBlockInfo(DrawContext c, MinecraftClient mc, int w, int h) {
        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK
            || !(mc.crosshairTarget instanceof BlockHitResult hit)) return;
        var pos = hit.getBlockPos();
        String name = mc.world.getBlockState(pos).getBlock().getName().getString();
        String text = name + "  " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        int width = Math.min(220, mc.textRenderer.getWidth(text) + 18);
        int x = (w - width) / 2, y = h - ((Config.ON[66] || Config.ON[60]) ? 88 : 58);
        Draw.round(c, x, y, width, 20, 6, 0xC9180F0F);
        c.drawCenteredTextWithShadow(mc.textRenderer, mc.textRenderer.trimToWidth(text, width - 10), w / 2, y + 6, 0xFFF0ECF8);
    }

    private static void drawHeldItem(DrawContext c, MinecraftClient mc, int w, int h) {
        ItemStack stack = mc.player.getMainHandStack();
        if (stack.isEmpty()) return;
        String name = mc.textRenderer.trimToWidth(stack.getName().getString(), 100);
        int x = w - 126, y = h - 64;
        Draw.round(c, x, y, 118, 27, 6, 0xB9180F0F);
        c.drawItem(stack, x + 5, y + 5);
        c.drawTextWithShadow(mc.textRenderer, name, x + 27, y + 5, 0xFFF0ECF8);
        if (stack.isDamageable()) {
            int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamage());
            c.drawTextWithShadow(mc.textRenderer, remaining + " / " + stack.getMaxDamage(), x + 27, y + 16, 0xFFA79596);
        } else if (stack.getCount() > 1) {
            c.drawTextWithShadow(mc.textRenderer, "x" + stack.getCount(), x + 27, y + 16, 0xFFA79596);
        }
    }

    private static void indicator(DrawContext c, int x, int y, String label, boolean active) {
        int bg = active ? 0xD9234935 : 0xB9180F0F;
        Draw.round(c, x, y, 70, 18, 5, bg);
        Draw.round(c, x + 5, y + 6, 5, 5, 3, active ? 0xFF69D99A : 0xFF827273);
        c.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, label, x + 15, y + 5,
            active ? 0xFFBDF5D1 : 0xFF9E898A);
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
        int panelW = 158, panelH = Config.ON[69] ? 61 : 48;
        Draw.round(c, bx - 1, by - 1, panelW + 2, panelH + 2, 9, accent);
        Draw.round(c, bx, by, panelW, panelH, 8, withAlpha(0x191010, targetVisibility * 0.97f));

        var tr = mc.textRenderer;
        String name = tr.trimToWidth(t.getName().getString(), 115);
        c.drawTextWithShadow(tr, name, bx + 9, by + 7, withAlpha(0xF5F0E6, targetVisibility));
        String type = t instanceof PlayerEntity ? "Игрок" : t.getType().getName().getString();
        c.drawTextWithShadow(tr, tr.trimToWidth(type, 92), bx + 9, by + 20, withAlpha(0xA39293, targetVisibility));
        String hp = String.format(java.util.Locale.ROOT, "%.1f / %.0f HP", t.getHealth(), t.getMaxHealth());
        c.drawTextWithShadow(tr, hp, bx + 9, by + 33, withAlpha(0xF5F0E6, targetVisibility));
        if (Config.ON[69]) {
            String distance = String.format(java.util.Locale.ROOT, "%.1f м", mc.player == null ? 0f : mc.player.distanceTo(t));
            c.drawTextWithShadow(tr, distance, bx + 9, by + 47, withAlpha(0xC8B2B3, targetVisibility));
        }

        int barX = bx + 91, barY = by + 34, barW = 56;
        Draw.round(c, barX, barY, barW, 5, 2, withAlpha(0x3E3233, targetVisibility));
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
        Draw.round(c, 6, y, tr.getWidth(text) + 14, 16, 5, 0xB0141010);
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
        Draw.round(c, x, y, w, 20, 4, k.isPressed() ? 0xE0000000 | Config.color() : 0x90141010);
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, t, x + w / 2, y + 6, 0xFFFFFFFF);
    }
}
