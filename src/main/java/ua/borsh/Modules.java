package ua.borsh;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Target ESP target tracking and Auto Eat logic (client tick). */
public final class Modules {
    private static LivingEntity espTarget;
    private static long espAt;
    private static boolean eating;
    private static int prevSlot = -1, eatTicks;
    private static int lastSelectedSlot = -1, previousSelectedSlot = -1, lockedSlot = -1;

    private Modules() {}

    public static void tick(MinecraftClient mc) {
        if (mc.targetedEntity instanceof LivingEntity le && le.isAlive() && le != mc.player) {
            espTarget = le; espAt = System.currentTimeMillis();
        }
        autoEat(mc);
    }

    /** J swaps the current hotbar slot with the previously selected one; K locks/unlocks a slot. */
    public static void handleSlotKeys(MinecraftClient mc, net.minecraft.client.option.KeyBinding fastSwap,
                                       net.minecraft.client.option.KeyBinding lockSlot) {
        if (mc.player == null) return;
        var inventory = mc.player.getInventory();
        int selected = inventory.selectedSlot;
        if (lastSelectedSlot < 0) lastSelectedSlot = selected;
        if (!Config.ON[101]) {
            lockedSlot = -1;
            while (lockSlot.wasPressed()) { }
        } else if (lockSlot.wasPressed()) {
            if (lockedSlot == selected) {
                lockedSlot = -1;
                Hud.notify("Lock Slot", "Слот разблокирован");
            } else {
                lockedSlot = selected;
                Hud.notify("Lock Slot", "Слот " + (lockedSlot + 1) + " заблокирован");
            }
        }
        if (lockedSlot >= 0) {
            if (selected != lockedSlot) inventory.selectedSlot = lockedSlot;
            lastSelectedSlot = lockedSlot;
            while (fastSwap.wasPressed()) { }
            return;
        }
        selected = inventory.selectedSlot;
        if (selected != lastSelectedSlot) {
            previousSelectedSlot = lastSelectedSlot;
            lastSelectedSlot = selected;
        }
        boolean swapPressed = false;
        if (Config.ON[100]) swapPressed = fastSwap.wasPressed();
        else while (fastSwap.wasPressed()) { }
        if (swapPressed && previousSelectedSlot >= 0 && previousSelectedSlot < 9) {
            int current = inventory.selectedSlot;
            inventory.selectedSlot = previousSelectedSlot;
            previousSelectedSlot = current;
            lastSelectedSlot = inventory.selectedSlot;
        }
    }

    public static int lockedSlot() { return lockedSlot; }

    /** Last aimed living entity, kept for 3 seconds after you look away. */
    public static LivingEntity espTarget() {
        var t = espTarget;
        if (t == null || !t.isAlive() || System.currentTimeMillis() - espAt > 3000) return null;
        var p = MinecraftClient.getInstance().player;
        return p != null && p.squaredDistanceTo(t) < 40 * 40 ? t : null;
    }

    private static boolean bad(Item i) {
        return i == Items.ROTTEN_FLESH || i == Items.SPIDER_EYE || i == Items.PUFFERFISH || i == Items.POISONOUS_POTATO
            || i == Items.CHORUS_FRUIT || i == Items.GOLDEN_APPLE || i == Items.ENCHANTED_GOLDEN_APPLE || i == Items.SUSPICIOUS_STEW;
    }

    private static int findFood(net.minecraft.entity.player.PlayerEntity p) {
        int best = -1, bestFood = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (st.isEmpty() || !st.contains(DataComponentTypes.FOOD) || bad(st.getItem())) continue;
            int n = st.get(DataComponentTypes.FOOD).nutrition();
            if (n > bestFood) { bestFood = n; best = i; }
        }
        return best;
    }

    private static void stopEat(MinecraftClient mc) {
        if (!eating) return;
        mc.options.useKey.setPressed(false);
        if (prevSlot >= 0 && mc.player != null) mc.player.getInventory().selectedSlot = prevSlot;
        eating = false; prevSlot = -1;
    }

    private static void autoEat(MinecraftClient mc) {
        if (!Config.ON[84]) { stopEat(mc); return; }
        var p = mc.player;
        int food = p.getHungerManager().getFoodLevel();
        if (eating) {
            eatTicks++;
            if (food >= 20 || mc.currentScreen != null || (eatTicks > 5 && !p.isUsingItem())) stopEat(mc);
            else mc.options.useKey.setPressed(true);
            return;
        }
        if (mc.currentScreen != null || p.isUsingItem()) return;
        if (food > (int) (6 + Config.VAL[84] * 14)) return;
        int slot = findFood(p);
        if (slot < 0) return;
        prevSlot = p.getInventory().selectedSlot;
        p.getInventory().selectedSlot = slot;
        eating = true; eatTicks = 0;
        mc.options.useKey.setPressed(true);
    }
}
