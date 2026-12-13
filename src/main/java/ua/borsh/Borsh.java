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
    public static KeyBinding zoom, menu;
    private boolean wasGround = true;

    private static int pet;

    public void onInitializeClient() {
        try {
            pet = Integer.parseInt(java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("borshpet.txt")).trim());
        } catch (java.io.IOException | NumberFormatException e) { pet = 0; }
        Config.load();
        menu = KeyBindingHelper.registerKeyBinding(new KeyBinding("Открыть меню",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "Borsh Visual"));
        zoom = KeyBindingHelper.registerKeyBinding(new KeyBinding("Зум",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, "Borsh Visual"));
        KeyBinding emote = KeyBindingHelper.registerKeyBinding(new KeyBinding("Анимации",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "Borsh Visual"));
        HudRenderCallback.EVENT.register((ctx, tick) -> Hud.render(ctx));

        AttackEntityCallback.EVENT.register((player, world, hand, e, hit) -> {
            if (world.isClient && Config.ON[5]) for (int i = 0; i < 5 + (int) (Config.VAL[5] * 45); i++) {
                world.addParticle(new DustParticleEffect(i % 3 == 0 ? 0x5FBF4A : Config.color(5), 1f),
                    e.getX() + rnd(), e.getY() + e.getHeight() / 2 + rnd(), e.getZ() + rnd(), 0, 0, 0);
            }
            if (world.isClient) {
                if (Config.ON[25]) sound("click", Config.VAL[25]);
                if (Config.ON[26]) sound("uwu", Config.VAL[26]);
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.wasPressed()) mc.setScreen(new MenuScreen());
            if (mc.currentScreen != null && mc.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) mc.setScreen(new BorshTitle());
            if (mc.player == null || mc.world == null || mc.isPaused()) return;
            while (emote.wasPressed()) mc.setScreen(new EmoteScreen());
            Emotes.tick(mc);
            var p = mc.player;
            if (pet > 0) {
                double k = System.currentTimeMillis() / 500.0;
                if (p.age % 4 == 0) mc.world.addParticle(
                    petParticle(),
                    p.getX() + Math.cos(k) * 0.9, p.getY() + 1.7 + Math.sin(k * 2) * 0.15, p.getZ() + Math.sin(k) * 0.9, 0, 0, 0);
            }
            var nv = net.minecraft.entity.effect.StatusEffects.NIGHT_VISION;
            var cur = p.getStatusEffect(nv);
            if (Config.ON[28] && cur == null)
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(nv, -1, 0, false, false, false));
            else if (!Config.ON[28] && cur != null && cur.isInfinite() && !cur.shouldShowIcon()) p.removeStatusEffect(nv);
            if (Config.ON[27]) leaves(mc);
            boolean moved = p.getX() != p.prevX || p.getZ() != p.prevZ;
            if (Config.ON[6] && moved) dust(mc, p.getX(), p.getY() + 0.1, p.getZ(), 0.4f + Config.VAL[6] * 1.6f, Config.color(6));
            if (Config.ON[7] && wasGround && !p.isOnGround() && p.getVelocity().y > 0) ring(mc, p.getY() + 0.05, 0.4 + Config.VAL[7], 36, Config.color(7));
            if (Config.ON[8] && !mc.options.getPerspective().isFirstPerson())
                for (int i = 0; i < 3; i++) ring(mc, p.getY() + p.getHeight() + 0.35 - i * 0.12, (0.15 + i * 0.22) * (0.5 + Config.VAL[8]), 10 + i * 8, Config.color(8));
            if (Config.ON[13]) for (int i = 0; i < 1 + (int) (Config.VAL[13] * 11); i++)
                mc.world.addParticle(net.minecraft.particle.ParticleTypes.SNOWFLAKE,
                    p.getX() + rnd() * 24, p.getY() + 3 + Math.random() * 6, p.getZ() + rnd() * 24,
                    rnd() * 0.03, -0.05, rnd() * 0.03);
            if (Config.ON[14] && Math.random() < Config.VAL[14] * 0.5)
                mc.world.addParticle(net.minecraft.particle.ParticleTypes.END_ROD,
                    p.getX() + rnd() * 18, p.getY() + Math.random() * 3, p.getZ() + rnd() * 18, 0, 0.01, 0);
            wasGround = p.isOnGround();
        });
    }

    private static net.minecraft.particle.ParticleEffect petParticle() {
        return switch (pet) {
            case 1 -> net.minecraft.particle.ParticleTypes.SOUL_FIRE_FLAME;
            case 2 -> net.minecraft.particle.ParticleTypes.HEART;
            case 4 -> net.minecraft.particle.ParticleTypes.SNOWFLAKE;
            case 5 -> net.minecraft.particle.ParticleTypes.END_ROD;
            case 6 -> net.minecraft.particle.ParticleTypes.CHERRY_LEAVES;
            case 7 -> new DustParticleEffect(0xC2185B, 1f);
            default -> net.minecraft.particle.ParticleTypes.NOTE;
        };
    }

    private static void sound(String name, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
            net.minecraft.sound.SoundEvent.of(net.minecraft.util.Identifier.of("borshvisual", name)), 1f, volume));
    }

    private static void leaves(MinecraftClient mc) {
        for (int i = 0; i < 20 + (int) (Config.VAL[27] * 180); i++) {
            var pos = mc.player.getBlockPos().add((int) (rnd() * 26), (int) (Math.random() * 12) - 2, (int) (rnd() * 26));
            var state = mc.world.getBlockState(pos);
            if (!(state.getBlock() instanceof net.minecraft.block.LeavesBlock) || !mc.world.getBlockState(pos.down()).isAir()) continue;
            mc.world.addParticle(state.isOf(net.minecraft.block.Blocks.CHERRY_LEAVES)
                    ? net.minecraft.particle.ParticleTypes.CHERRY_LEAVES : net.minecraft.particle.ParticleTypes.PALE_OAK_LEAVES,
                pos.getX() + Math.random(), pos.getY() - 0.05, pos.getZ() + Math.random(), 0, 0, 0);
        }
    }

    private static double rnd() { return (Math.random() - 0.5) * 0.9; }

    private static void dust(MinecraftClient mc, double x, double y, double z, float size, int color) {
        mc.world.addParticle(new DustParticleEffect(color, size), x, y, z, 0, 0, 0);
    }

    private static void ring(MinecraftClient mc, double y, double r, int n, int color) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            dust(mc, mc.player.getX() + Math.cos(a) * r, y, mc.player.getZ() + Math.sin(a) * r, 0.5f, color);
        }
    }
}
