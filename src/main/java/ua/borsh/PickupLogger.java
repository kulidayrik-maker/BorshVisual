package ua.borsh;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.Map;

/** Item Pickup Logger: writes picked-up items to chat. Optional filter: only donate (named / lore) items. */
public final class PickupLogger {
    private static Map<String, Integer> last;
    private static Object lastWorld;
    private static int tick;

    private PickupLogger() {}

    public static void tick(MinecraftClient mc) {
        if (!Config.ON[78]) { last = null; return; }
        if (mc.world != lastWorld) { lastWorld = mc.world; last = null; }
        if (++tick % 4 != 0) return;
        Map<String, Integer> now = snapshot(mc);
        // moving items inside inventories/chests is not a pickup: only log with no screen open
        if (last != null && mc.currentScreen == null) {
            for (var e : now.entrySet()) {
                int diff = e.getValue() - last.getOrDefault(e.getKey(), 0);
                if (diff > 0) mc.player.sendMessage(Text.literal("§c[BV] §f+" + diff + " §7" + e.getKey()), false);
            }
        }
        last = now;
    }

    private static Map<String, Integer> snapshot(MinecraftClient mc) {
        Map<String, Integer> map = new HashMap<>();
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            if (st.isEmpty()) continue;
            if (Config.ON[79] && !isDonate(st)) continue;
            map.merge(st.getName().getString(), st.getCount(), Integer::sum);
        }
        return map;
    }

    private static boolean isDonate(ItemStack st) {
        return st.contains(DataComponentTypes.CUSTOM_NAME) || st.contains(DataComponentTypes.LORE);
    }
}
