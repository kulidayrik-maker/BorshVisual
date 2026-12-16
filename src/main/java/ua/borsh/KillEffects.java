package ua.borsh;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Local-only cosmetic kill effects. No entities, damage, or world changes are created. */
public final class KillEffects {
    private static final List<Flight> ACTIVE = new ArrayList<>();
    private static boolean enabled = true;
    private static int selected = 0; // 0=SHAHED, 1=Lightning, 2=Black Hole, 3=Soul Fire, 4=Void, 5=Meteor
    public static int getSelected() { return selected; }
    public static void setSelected(int value) {
        selected = Math.max(0, Math.min(5, value)); enabled = true;
        try { java.nio.file.Files.writeString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("borshkillfx.txt"),
            new String[]{"SHAHED","Lightning","Black Hole","Soul Fire","Void","Meteor"}[selected]); } catch (java.io.IOException ignored) {}
    }
    private static final class Flight {
        final Vec3d target, start;
        int age;
        Flight(Vec3d target) {
            this.target = target;
            double a = Math.random() * Math.PI * 2.0;
            double distance = 25.0 + Math.random() * 9.0;
            this.start = target.add(Math.cos(a) * distance, 23.0 + Math.random() * 8.0, Math.sin(a) * distance);
        }
    }
    private KillEffects() {}

    public static void setEnabled(boolean value) { enabled = value; }
    public static boolean isEnabled() { return enabled && Config.ON[33]; }
    public static void trigger(Vec3d target) {
        if (enabled && Config.ON[33] && target != null) ACTIVE.add(new Flight(target));
    }
    public static void preview(MinecraftClient mc) {
        if (mc.player != null) ACTIVE.add(new Flight(mc.player.getPos().add(0, 0.1, 0)));
    }

    public static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null || !Config.ON[33] || !enabled) { ACTIVE.clear(); return; }
        Iterator<Flight> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Flight f = it.next();
            int age = f.age++;
            if (age < 82) {
                double t = age / 82.0;
                // Long, high approach followed by a steep final dive.
                double eased = t < 0.72 ? t * 0.88 : 0.6336 + Math.pow((t - 0.72) / 0.28, 2.0) * 0.3664;
                Vec3d p = f.start.lerp(f.target, eased);
                if (age % 12 == 0) mc.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
                    net.minecraft.sound.SoundEvents.ENTITY_PHANTOM_FLAP, 0.55f + (float)t * 0.45f, 0.42f));
                double dx = f.target.x - f.start.x, dz = f.target.z - f.start.z;
                double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
                double px = -dz / len, pz = dx / len;
                // Tiny particle-built silhouette: fuselage and short swept wings.
                mc.world.addParticle(new DustParticleEffect(0x777D83, 1.15f), p.x, p.y, p.z, 0, 0, 0);
                mc.world.addParticle(new DustParticleEffect(0xA3A8AC, 0.82f), p.x + px * 0.42, p.y, p.z + pz * 0.42, 0, 0, 0);
                mc.world.addParticle(new DustParticleEffect(0xA3A8AC, 0.82f), p.x - px * 0.42, p.y, p.z - pz * 0.42, 0, 0, 0);
                mc.world.addParticle(ParticleTypes.SMOKE, p.x, p.y - 0.12, p.z, 0, -0.025, 0);
                if (age % 2 == 0) mc.world.addParticle(ParticleTypes.CLOUD, p.x, p.y - 0.1, p.z, 0, -0.015, 0);
            } else if (age == 82) {
                mc.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
                    net.minecraft.sound.SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.85f, 0.65f));
                mc.world.addParticle(ParticleTypes.EXPLOSION, f.target.x, f.target.y + 0.2, f.target.z, 0, 0, 0);
                int primary = switch (selected) { case 1 -> 0x55C8FF; case 2 -> 0x271A3D; case 3 -> 0xFF6B35; case 4 -> 0x8B5CFF; case 5 -> 0xFFB347; default -> 0xFF6A32; };
                for (int i = 0; i < 34; i++) {
                    double a = Math.random() * Math.PI * 2;
                    double speed = 0.025 + Math.random() * 0.13;
                    if (selected == 1) mc.world.addParticle(ParticleTypes.ELECTRIC_SPARK, f.target.x, f.target.y + .3, f.target.z, Math.cos(a)*speed, Math.random()*.16, Math.sin(a)*speed);
                    else if (selected == 2) mc.world.addParticle(ParticleTypes.PORTAL, f.target.x, f.target.y + .3, f.target.z, -Math.cos(a)*speed, .02, -Math.sin(a)*speed);
                    else if (selected == 3 || selected == 5 || selected == 0) mc.world.addParticle(ParticleTypes.FLAME, f.target.x, f.target.y + .15, f.target.z, Math.cos(a)*speed, Math.random()*.14, Math.sin(a)*speed);
                    else mc.world.addParticle(new DustParticleEffect(primary, 1.35f), f.target.x, f.target.y+.25, f.target.z, Math.cos(a)*speed, .04, Math.sin(a)*speed);
                }
                for (int i = 0; i < 22; i++) {
                    double a = Math.random() * Math.PI * 2;
                    mc.world.addParticle(selected == 2 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.LARGE_SMOKE,
                        f.target.x, f.target.y + 0.25, f.target.z,
                        Math.cos(a) * 0.035, 0.025 + Math.random() * 0.05, Math.sin(a) * 0.035);
                }
            } else if (age < 100) {
                if (age % 2 == 0) mc.world.addParticle(ParticleTypes.LARGE_SMOKE,
                    f.target.x + (Math.random() - .5) * .5, f.target.y + .3 + Math.random() * .5,
                    f.target.z + (Math.random() - .5) * .5, 0, .035, 0);
            } else it.remove();
        }
    }
}
