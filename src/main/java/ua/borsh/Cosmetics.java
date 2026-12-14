package ua.borsh;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.Properties;

/** Cosmetic-only local effects. Remote cosmetics require a compatible server-side sync bridge. */
public final class Cosmetics {
    public static final String[] AURAS = {"Магическая", "Тёмная", "Электрическая", "Космическая"};
    public static final String[] WINGS = {"Энергетические", "Фиолетовые", "Тёмные"};
    public static int aura = 0, wings = 0;
    public static boolean auraEnabled = true, wingsEnabled = true;
    private static int pulse;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-cosmetics.properties");
    private Cosmetics() {}
    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Properties p = new Properties();
            try (var in = Files.newInputStream(FILE)) { p.load(in); }
            aura = Math.floorMod(Integer.parseInt(p.getProperty("aura", "0")), AURAS.length);
            wings = Math.floorMod(Integer.parseInt(p.getProperty("wings", "0")), WINGS.length);
            auraEnabled = Boolean.parseBoolean(p.getProperty("auraEnabled", "true"));
            wingsEnabled = Boolean.parseBoolean(p.getProperty("wingsEnabled", "true"));
        } catch (Exception ignored) {}
    }
    public static void save() {
        try {
            Properties p = new Properties(); p.setProperty("aura", ""+aura); p.setProperty("wings", ""+wings);
            p.setProperty("auraEnabled", ""+auraEnabled); p.setProperty("wingsEnabled", ""+wingsEnabled);
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "BorshVisual v20 cosmetics"); }
        } catch (Exception ignored) {}
    }
    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.player.age % (Config.ON[34] ? 4 : 2) != 0) return;
        var p = mc.player; pulse++;
        int[] colors = {0xB388FF, 0x292333, 0x55C8FF, 0x8B5CFF};
        int color = colors[aura];
        if (auraEnabled) {
            double r = 0.72 + Math.sin(pulse * .08) * .08;
            for (int i=0;i<(Config.ON[34] ? 4 : 8);i++) {
                double a = pulse*.035 + Math.PI*2*i/8;
                mc.world.addParticle(new DustParticleEffect(color, .75f), p.getX()+Math.cos(a)*r,
                    p.getY()+.12+(i%3)*.42, p.getZ()+Math.sin(a)*r, 0, .012, 0);
            }
            if (aura == 2 && pulse%5==0) mc.world.addParticle(ParticleTypes.ELECTRIC_SPARK,
                p.getX()+(Math.random()-.5),p.getY()+Math.random()*1.7,p.getZ()+(Math.random()-.5),0,0,0);
            if (aura == 3 && pulse%4==0) mc.world.addParticle(ParticleTypes.END_ROD,
                p.getX()+(Math.random()-.5)*1.3,p.getY()+Math.random()*1.8,p.getZ()+(Math.random()-.5)*1.3,0,.015,0);
            if (aura == 1 && pulse%5==0) mc.world.addParticle(ParticleTypes.LARGE_SMOKE,
                p.getX()+(Math.random()-.5),p.getY()+Math.random()*1.5,p.getZ()+(Math.random()-.5),0,.012,0);
        }
        // Stylized animated wing silhouette made from particles; intentionally cosmetic and lightweight.
        if (wingsEnabled && !mc.options.getPerspective().isFirstPerson() && pulse%(Config.ON[34] ? 4 : 2)==0) {
            double flap = Math.sin(pulse*.22)*.16;
            for (int side : new int[]{-1,1}) for (int i=0;i<(Config.ON[34] ? 4 : 9);i++) {
                double spread=.22+i*.105;
                double x=p.getX()+side*spread;
                double y=p.getY()+1.02+i*.055+Math.sin(i*.48+pulse*.22)*.13+flap*(i+1)/8.0;
                double z=p.getZ()-.16-i*.025;
                int wingColor=wings==2?0x4C405B:(wings==1?0xB388FF:0x75D9FF);
                mc.world.addParticle(new DustParticleEffect(wingColor,.8f),x,y,z,side*.003,Math.cos(pulse*.22+i*.35)*.008,-.006);
                if(i%2==0&&!Config.ON[34]) mc.world.addParticle(ParticleTypes.END_ROD,x,y,z,side*.006,.006,-.01);
            }
        }
    }
}
