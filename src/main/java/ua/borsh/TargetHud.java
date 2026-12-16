package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import java.util.Locale;

/** Плашка у прицела: на кого смотришь, что он делает и сколько ещё осталось (например, доедает яблоко). */
public class TargetHud {
    private static float alpha, shownProgress;
    private static PlayerEntity last, useOwner;
    private static int maxUse;

    /** Ближайший игрок, на которого направлен взгляд (до range блоков). */
    public static PlayerEntity pick(MinecraftClient mc, double range) {
        var cam = mc.player.getCameraPosVec(1f);
        var end = cam.add(mc.player.getRotationVec(1f).multiply(range));
        PlayerEntity best = null;
        double bestD = range * range;
        for (var p : mc.world.getPlayers()) {
            if (p == mc.player || p.isSpectator() || !p.isAlive()) continue;
            var hit = p.getBoundingBox().expand(0.1).raycast(cam, end);
            if (hit.isPresent()) {
                double d = cam.squaredDistanceTo(hit.get());
                if (d < bestD) { bestD = d; best = p; }
            }
        }
        return best;
    }

    private static String verb(String action) {
        return switch (action) {
            case "EAT" -> "Ест"; case "DRINK" -> "Пьёт"; case "BLOCK" -> "Блокирует щитом";
            case "BOW" -> "Натягивает лук"; case "SPEAR" -> "Замахивается трезубцем"; case "CROSSBOW" -> "Заряжает арбалет";
            case "SPYGLASS" -> "Смотрит в подзорную трубу"; case "TOOT_HORN" -> "Трубит в рог"; case "BRUSH" -> "Чистит";
            default -> "Использует";
        };
    }

    private static int col(float a, int rgb) { return (Math.max(4, Math.min(255, (int) (a * 255))) << 24) | (rgb & 0xFFFFFF); }

    public static void render(DrawContext c) {
        if (!PerformanceOptimizer.allowExtraHud()) return;
        var mc = MinecraftClient.getInstance();
        boolean show = mc.player != null && mc.world != null && !mc.options.hudHidden && mc.currentScreen == null;
        PlayerEntity target = show ? pick(mc, 24) : null;
        if (target != null) last = target;
        alpha += ((target != null ? 1f : 0f) - alpha) * 0.22f;
        if (!show || alpha < 0.04f || last == null || !last.isAlive()) return;

        PlayerEntity p = last;
        String act, left = "";
        float prog = -1;
        if (p.isUsingItem()) {
            var stack = p.getActiveItem();
            int rem = p.getItemUseTimeLeft();
            if (useOwner != p) { useOwner = p; maxUse = 0; }
            maxUse = Math.max(maxUse, rem);
            act = verb(stack.getUseAction().name()) + " " + stack.getName().getString();
            if (rem < 1200 && maxUse > 0) {
                prog = 1f - rem / (float) maxUse;
                left = String.format(Locale.ROOT, "ещё %.1f с", rem / 20f);
            }
        } else {
            useOwner = null; maxUse = 0;
            var an = Emotes.animOf(p);
            double speed = p.getVelocity().horizontalLengthSquared();
            if (an != null && an.weight() > 0.3f) act = "Танцует: " + Emotes.typeName(an.type());
            else if (p.isSleeping()) act = "Спит";
            else if (p.isSwimming()) act = "Плывёт";
            else if (p.isClimbing()) act = "Лезет";
            else if (p.isSneaking()) act = "Крадётся";
            else if (p.isSprinting()) act = "Бежит";
            else if (speed > 0.0004) act = "Идёт";
            else act = "Стоит";
        }
        shownProgress += (Math.max(0f, prog) - shownProgress) * 0.3f;

        var tr = mc.textRenderer;
        int w = 176, h = prog >= 0 ? 50 : 38;
        int x = mc.getWindow().getScaledWidth() / 2 + 16 + (int) ((1f - alpha) * 12), y = mc.getWindow().getScaledHeight() / 2 - h / 2;
        int accent = Config.color();
        Draw.round(c, x - 1, y - 1, w + 2, h + 2, 9, col(alpha * 0.9f, accent));
        Draw.round(c, x, y, w, h, 8, col(alpha * 0.92f, 0x120A0C));
        if (alpha > 0.6f && p instanceof AbstractClientPlayerEntity ap) PlayerSkinDrawer.draw(c, ap.getSkinTextures(), x + 6, y + 6, 22);
        c.drawTextWithShadow(tr, Emotes.withBadge(p.getName()), x + 34, y + 6, col(alpha, 0xFFFFFF));
        float hp = Math.max(0f, Math.min(1f, p.getHealth() / Math.max(1f, p.getMaxHealth())));
        Draw.round(c, x + 34, y + 18, 100, 5, 2, col(alpha, 0x3A2A2C));
        if (hp > 0.02f) Draw.round(c, x + 34, y + 18, Math.max(4, (int) (100 * hp)), 5, 2, col(alpha, hp > 0.5f ? 0x5FD36B : hp > 0.25f ? 0xFFB74D : 0xE5384F));
        c.drawTextWithShadow(tr, String.format(Locale.ROOT, "♥ %.0f", p.getHealth()), x + 140, y + 16, col(alpha, 0xFF8DA0));
        c.drawTextWithShadow(tr, act, x + 6, y + 31, col(alpha, 0xE8DADA));
        if (prog >= 0) {
            int bw = w - 12;
            Draw.round(c, x + 6, y + 42, bw, 4, 2, col(alpha, 0x3A2A2C));
            Draw.round(c, x + 6, y + 42, Math.max(4, (int) (bw * Math.min(1f, shownProgress))), 4, 2, col(alpha, accent));
            c.drawTextWithShadow(tr, left, x + w - 6 - tr.getWidth(left), y + 31, col(alpha, accent));
        }
    }
}
