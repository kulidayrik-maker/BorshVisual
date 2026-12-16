package ua.borsh;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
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
    public static KeyBinding duo, wheel, zoom, menu, partyMarker, phraseKey, graffitiKey, fastSwapKey, lockSlotKey;
    private boolean wasGround = true;
    private float lastHealth = -1f;
    private net.minecraft.entity.LivingEntity lastTrackedTarget;
    private int killConfigPoll;
    private int footstepClock;
    private boolean wasAirborne;
    private int wearableConfigPoll;

    public static int pet;   // питомец из лаунчера (config/borshpet.txt)
    public static int cosmetic; // косметический эффект из лаунчера (config/borshcosmetic.txt)

    /** Reload the one wearable slot from the active gameDirectory config. */
    private static void reloadWearableState() {
        if (ModelCosmetics.isEquipped()) {
            pet = 0;
            cosmetic = 0;
            Cosmetics.disableLegacyWings();
            return;
        }
        var cfg = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
        try {
            pet = Math.max(0, Math.min(7, Integer.parseInt(java.nio.file.Files.readString(cfg.resolve("borshpet.txt")).trim())));
        } catch (java.io.IOException | NumberFormatException e) { pet = 0; }
        try {
            cosmetic = Math.max(0, Math.min(5, Integer.parseInt(java.nio.file.Files.readString(cfg.resolve("borshcosmetic.txt")).trim())));
        } catch (java.io.IOException | NumberFormatException e) { cosmetic = 0; }
        if (pet > 0 || cosmetic > 0) Cosmetics.disableLegacyWings();
    }

    public void onInitializeClient() {
        try {
            String selected = java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("borshkillfx.txt")).trim();
            KillEffects.setSelected(killIndex(selected));
        } catch (java.io.IOException e) { KillEffects.setEnabled(false); }
        Config.load();
        PerformanceOptimizer.load();
        WeatherSystem.load();
        Config.ON[110] = WeatherSystem.enabled();
        Cosmetics.load();
        reloadWearableState();
        DiscordPresence.start();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> DiscordPresence.stop());
        Friends.load();
        ClientSendMessageEvents.ALLOW_COMMAND.register(CommandSafe::allow);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Emotes.leave());
        menu = KeyBindingHelper.registerKeyBinding(new KeyBinding("Открыть меню",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "Borsh Visual"));
        zoom = KeyBindingHelper.registerKeyBinding(new KeyBinding("Зум",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, "Borsh Visual"));
        partyMarker = KeyBindingHelper.registerKeyBinding(new KeyBinding("Поставить Party-метку",
            InputUtil.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "Borsh Visual"));
        KeyBinding emote = KeyBindingHelper.registerKeyBinding(new KeyBinding("Анимации",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "Borsh Visual"));
        wheel = KeyBindingHelper.registerKeyBinding(new KeyBinding("Круговое меню анимаций",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "Borsh Visual"));
        phraseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("Быстрые фразы",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_P, "Borsh Visual"));
        graffitiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("Граффити",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "Borsh Visual"));
        fastSwapKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("Fast Swap",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "Borsh Visual"));
        lockSlotKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("Lock Slot",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "Borsh Visual"));
        duo = KeyBindingHelper.registerKeyBinding(new KeyBinding("Совместные анимации (на друга)",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "Borsh Visual"));
        HudRenderCallback.EVENT.register((ctx, tick) -> Hud.render(ctx));
        HudRenderCallback.EVENT.register((ctx, tick) -> TargetHud.render(ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(WorldVisuals::render);

        AttackEntityCallback.EVENT.register((player, world, hand, e, hit) -> {
            if (world.isClient && PerformanceOptimizer.allowDecorativeEffects() && Config.ON[31]) Hud.hitMarker();
            if (world.isClient && PerformanceOptimizer.allowDecorativeEffects() && Config.ON[92]) Hud.registerHit(e);
            if (world.isClient && PerformanceOptimizer.allowDecorativeEffects() && Config.ON[96]) WorldVisuals.spawnHitBubble(e);
            if (world.isClient && Config.ON[103] && e instanceof net.minecraft.entity.player.PlayerEntity target
                    && Friends.has(target.getName().getString())) return ActionResult.FAIL;
            if (world.isClient && PerformanceOptimizer.allowBorshParticles() && Config.ON[46] && player.fallDistance > 0.1f && !player.isOnGround()) particleBurst(world, e.getX(), e.getY()+e.getHeight()*.5, e.getZ(), net.minecraft.particle.ParticleTypes.CRIT, 12);
            if (world.isClient && PerformanceOptimizer.allowBorshParticles() && Config.ON[57]) particleBurst(world, e.getX(), e.getY()+e.getHeight()*.5, e.getZ(), net.minecraft.particle.ParticleTypes.ELECTRIC_SPARK, 18);
            if (world.isClient && PerformanceOptimizer.allowBorshParticles() && Config.ON[5]) for (int i = 0; i < (Config.ON[34] ? 2 : 5) + (int) (Config.VAL[5] * (Config.ON[34] ? 8 : 45)); i++) {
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
            PerformanceOptimizer.syncGameOptions(mc);
            DiscordPresence.tick(mc);
            ModelCosmetics.tick(mc);
            if (++wearableConfigPoll >= 10) {
                wearableConfigPoll = 0;
                reloadWearableState();
            }
            // Right Shift is handled by KeyboardMenuMixin for every screen, including focused text inputs.
            while (menu.wasPressed()) { }
            while (partyMarker.wasPressed()) {
                if (mc.currentScreen == null && mc.player != null && mc.world != null) Party.markCurrentTarget(mc);
            }
            if (mc.currentScreen != null && mc.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) mc.setScreen(new BorshTitle());
            AutoCommand.tick(mc);
            if (mc.player == null || mc.world == null || mc.isPaused()) return;
            PickupLogger.tick(mc);
            Modules.handleSlotKeys(mc, fastSwapKey, lockSlotKey);
            Modules.tick(mc);
            if (++killConfigPoll >= 20) {
                killConfigPoll = 0;
                try {
                    String selected = java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance()
                        .getConfigDir().resolve("borshkillfx.txt")).trim();
                    KillEffects.setSelected(killIndex(selected));
                } catch (java.io.IOException e) { KillEffects.setEnabled(false); }
            }
            try {
                var demo = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("borshkilldemo.txt");
                if (java.nio.file.Files.exists(demo)) {
                    java.nio.file.Files.deleteIfExists(demo);
                    KillEffects.preview(mc);
                }
            } catch (java.io.IOException ignored) {}
            if (PerformanceOptimizer.allowDecorativeEffects()) KillEffects.tick(mc);
            Cosmetics.tick(mc);
            while (emote.wasPressed()) mc.setScreen(new EmoteScreen());
            while (wheel.wasPressed()) if (mc.currentScreen == null) mc.setScreen(new EmoteWheelScreen());
            while (phraseKey.wasPressed()) mc.setScreen(new PhraseScreen());
            while (graffitiKey.wasPressed()) mc.setScreen(new GraffitiScreen());
            while (duo.wasPressed()) if (mc.currentScreen == null) {
                var target = TargetHud.pick(mc, 8);
                if (target != null && Emotes.canSee(target)) mc.setScreen(new DuoScreen(target));
                else Hud.notify("Совместные анимации", "Посмотри на друга с Borsh (до 8 блоков) и нажми G");
            }
            Emotes.tick(mc);
            var p = mc.player;
            if (lastHealth < 0) lastHealth = p.getHealth();
            if (p.getHealth() < lastHealth - 0.01f) {
                if (Config.ON[32]) Hud.damageFlash();
                if (PerformanceOptimizer.allowBorshParticles() && Config.ON[47]) particleBurst(mc.world, p.getX(), p.getY()+p.getHeight()*.55, p.getZ(), net.minecraft.particle.ParticleTypes.DAMAGE_INDICATOR, 10);
            }
            lastHealth = p.getHealth();
            if (PerformanceOptimizer.allowDecorativeEffects() && mc.targetedEntity instanceof net.minecraft.entity.LivingEntity living) {
                if (lastTrackedTarget == living && !living.isAlive()) {
                    KillEffects.trigger(living.getPos().add(0, living.getHeight() * 0.45, 0));
                    lastTrackedTarget = null;
                } else if (living.isAlive()) lastTrackedTarget = living;
            } else lastTrackedTarget = null;
            var nv = net.minecraft.entity.effect.StatusEffects.NIGHT_VISION;
            var cur = p.getStatusEffect(nv);
            if (Config.ON[28] && cur == null)
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(nv, -1, 0, false, false, false));
            else if (!Config.ON[28] && cur != null && cur.isInfinite() && !cur.shouldShowIcon()) p.removeStatusEffect(nv);
            boolean moved = p.getX() != p.prevX || p.getZ() != p.prevZ;
            boolean jumped = wasGround && !p.isOnGround() && p.getVelocity().y > 0;
            boolean landed = wasAirborne && p.isOnGround();
            if (PerformanceOptimizer.allowDecorativeEffects()) {
                if (Config.ON[27] && !Config.ON[34] && p.age % 8 == 0) leaves(mc);
                if (Config.ON[6] && moved && (!Config.ON[34] || p.age % 3 == 0)) dust(mc, p.getX(), p.getY() + 0.1, p.getZ(), 0.4f + Config.VAL[6] * 1.6f, Config.color(6));
                if (jumped && Config.ON[7]) WorldVisuals.spawnWave(p.getX(), p.getY() + .045, p.getZ(), Config.color(7), 1, 0);
                if (jumped && Config.ON[39]) WorldVisuals.spawnWave(p.getX(), p.getY() + .055, p.getZ(), Config.color(39), 2, 0);
                if (landed && Config.ON[40]) WorldVisuals.spawnWave(p.getX(), p.getY() + .045, p.getZ(), Config.color(40), 2, 0);
                if (jumped && Config.ON[81]) WorldVisuals.spawnBlockWave(p.getX(), p.getY() + .02, p.getZ(), Config.color(81));
                if (landed && Config.ON[81]) WorldVisuals.spawnBlockWave(p.getX(), p.getY() + .02, p.getZ(), Config.color(81));
                if (jumped && Config.ON[55]) WorldVisuals.spawnWave(p.getX(), p.getY() + .065, p.getZ(), Config.color(55), 1, 120);
                if (PerformanceOptimizer.allowBorshParticles()) {
                    if (Config.ON[42] && moved && p.age%2==0) particle(mc,p,net.minecraft.particle.ParticleTypes.SOUL_FIRE_FLAME,0,.025,0);
                    if (Config.ON[43] && p.isSprinting() && p.age%2==0) particle(mc,p,net.minecraft.particle.ParticleTypes.CLOUD,0,.01,0);
                    if (Config.ON[48] && p.getHealth() <= 8 && p.age%8==0) particle(mc,p,net.minecraft.particle.ParticleTypes.HEART,0,.04,0);
                    if (Config.ON[49] && p.age%3==0) particle(mc,p,net.minecraft.particle.ParticleTypes.PORTAL,0,.025,0);
                    if (Config.ON[50] && p.age%5==0) particle(mc,p,net.minecraft.particle.ParticleTypes.END_ROD,0,.035,0);
                    if (Config.ON[51] && p.age%5==0) particle(mc,p,net.minecraft.particle.ParticleTypes.ASH,0,-.015,0);
                    if (Config.ON[52] && p.isSubmergedInWater() && p.age%3==0) particle(mc,p,net.minecraft.particle.ParticleTypes.BUBBLE,0,.04,0);
                    if (Config.ON[53] && p.isGliding() && p.age%2==0) particle(mc,p,net.minecraft.particle.ParticleTypes.FIREWORK,0,0,0);
                    if (Config.ON[56] && moved && p.age%2==0) particle(mc,p,net.minecraft.particle.ParticleTypes.GLOW,0,.02,0);
                    if (Config.ON[13] && !Config.ON[34] && p.age % 2 == 0) for (int i = 0; i < 1 + (int) (Config.VAL[13] * 7); i++)
                        mc.world.addParticle(net.minecraft.particle.ParticleTypes.SNOWFLAKE,
                            p.getX() + rnd() * 24, p.getY() + 3 + Math.random() * 6, p.getZ() + rnd() * 24,
                            rnd() * 0.03, -0.05, rnd() * 0.03);
                    if (Config.ON[14] && Math.random() < Config.VAL[14] * (Config.ON[34] ? 0.12 : 0.5))
                        mc.world.addParticle(net.minecraft.particle.ParticleTypes.END_ROD,
                            p.getX() + rnd() * 18, p.getY() + Math.random() * 3, p.getZ() + rnd() * 18, 0, 0.01, 0);
                }
                if (Config.ON[44] && moved && p.age%7==0) ring(mc,p.getY()+.04,.28,14,Config.color(44));
                if (Config.ON[45] && p.isOnGround() && moved && ++footstepClock%5==0) ring(mc,p.getY()+.035,.25,12,Config.color(45));
                if (Config.ON[54] && moved && p.age%2==0) dust(mc,p.getX(),p.getY()+.12,p.getZ(),.7f,Config.COLORS[(p.age/3)%Config.COLORS.length]);
            }
            wasAirborne = !p.isOnGround();
            wasGround = p.isOnGround();
        });
    }

    public static void toggleMenuHotkey() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen == null || mc.currentScreen instanceof BorshTitle) {
            mc.setScreen(new MenuScreen());
            return;
        }
        if (mc.currentScreen instanceof MenuScreen || mc.currentScreen instanceof FriendsScreen ||
            mc.currentScreen instanceof EmoteScreen || mc.currentScreen instanceof SettingsScreen ||
            mc.currentScreen instanceof HudScreen || mc.currentScreen instanceof V17Screen ||
            mc.currentScreen instanceof NotificationsScreen || mc.currentScreen instanceof PartyScreen) {
            mc.setScreen(null);
        }
    }

    private static void particle(MinecraftClient mc, net.minecraft.entity.player.PlayerEntity p, net.minecraft.particle.ParticleEffect type, double vx, double vy, double vz) {
        double x=p.getX()+(Math.random()-.5)*.8, y=p.getY()+.15+Math.random()*p.getHeight()*.8, z=p.getZ()+(Math.random()-.5)*.8;
        mc.world.addParticle(type,x,y,z,vx+(Math.random()-.5)*.025,vy,vz+(Math.random()-.5)*.025);
    }
    private static void particleBurst(net.minecraft.world.World world,double x,double y,double z,net.minecraft.particle.ParticleEffect type,int count) {
        for(int i=0;i<count;i++){ double a=Math.PI*2*i/count, v=.08+Math.random()*.12;
            world.addParticle(type,x,y,z,Math.cos(a)*v,(Math.random()-.3)*.14,Math.sin(a)*v); }
    }
    private static int killIndex(String name) {
        return switch (name.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "lightning" -> 1;
            case "black hole", "black_hole" -> 2;
            case "soul fire", "soul_fire" -> 3;
            case "void" -> 4;
            case "meteor" -> 5;
            default -> 0;
        };
    }

    private static void sound(String name, float volume) {
        MinecraftClient.getInstance().getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
            net.minecraft.sound.SoundEvent.of(net.minecraft.util.Identifier.of("borshvisual", name)), 1f, volume));
    }

    private static void leaves(MinecraftClient mc) {
        for (int i = 0; i < 3 + (int) (Config.VAL[27] * 9); i++) {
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
