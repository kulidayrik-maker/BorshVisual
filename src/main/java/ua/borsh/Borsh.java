package ua.borsh;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

public class Borsh implements ClientModInitializer {
    public static KeyBinding zoom;
    private boolean wasGround = true;

    public void onInitializeClient() {
        Config.load();
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding("Открыть меню",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "Borsh Visual"));
        zoom = KeyBindingHelper.registerKeyBinding(new KeyBinding("Зум",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, "Borsh Visual"));
        HudRenderCallback.EVENT.register((ctx, tick) -> Hud.render(ctx));

        AttackEntityCallback.EVENT.register((player, world, hand, e, hit) -> {
            if (world.isClient && Config.ON[5]) for (int i = 0; i < 25; i++) {
                world.addParticle(new DustParticleEffect(i % 3 == 0 ? 0x5FBF4A : Config.color(), 1f),
                    e.getX() + rnd(), e.getY() + e.getHeight() / 2 + rnd(), e.getZ() + rnd(), 0, 0, 0);
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.wasPressed()) mc.setScreen(new MenuScreen());
            if (mc.currentScreen != null && mc.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) mc.setScreen(new BorshTitle());
            if (mc.player == null || mc.world == null || mc.isPaused()) return;
            var p = mc.player;
            boolean moved = p.getX() != p.prevX || p.getZ() != p.prevZ;
            if (Config.ON[6] && moved) dust(mc, p.getX(), p.getY() + 0.1, p.getZ(), 1.2f);
            if (Config.ON[7] && wasGround && !p.isOnGround() && p.getVelocity().y > 0) ring(mc, p.getY() + 0.05, 0.9, 36);
            if (Config.ON[8] && !mc.options.getPerspective().isFirstPerson())
                for (int i = 0; i < 3; i++) ring(mc, p.getY() + p.getHeight() + 0.35 - i * 0.12, 0.15 + i * 0.22, 10 + i * 8);
            if (Config.ON[13]) for (int i = 0; i < 6; i++)
                mc.world.addParticle(net.minecraft.particle.ParticleTypes.SNOWFLAKE,
                    p.getX() + rnd() * 24, p.getY() + 3 + Math.random() * 6, p.getZ() + rnd() * 24,
                    rnd() * 0.03, -0.05, rnd() * 0.03);
            if (Config.ON[14] && Math.random() < 0.25)
                mc.world.addParticle(net.minecraft.particle.ParticleTypes.END_ROD,
                    p.getX() + rnd() * 18, p.getY() + Math.random() * 3, p.getZ() + rnd() * 18, 0, 0.01, 0);
            wasGround = p.isOnGround();
        });
    }

    private static double rnd() { return (Math.random() - 0.5) * 0.9; }

    private static void dust(MinecraftClient mc, double x, double y, double z, float size) {
        mc.world.addParticle(new DustParticleEffect(Config.color(), size), x, y, z, 0, 0, 0);
    }

    private static void ring(MinecraftClient mc, double y, double r, int n) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            dust(mc, mc.player.getX() + Math.cos(a) * r, y, mc.player.getZ() + Math.sin(a) * r, 0.5f);
        }
    }
}
