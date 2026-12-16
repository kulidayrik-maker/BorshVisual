package ua.borsh;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.ItemEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Direction;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Camera-relative 3D line geometry for cosmetic shapes; deliberately contains no particle spawners. */
public final class WorldVisuals {
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final List<HitBubble> HIT_BUBBLES = new ArrayList<>();
    private static final long WAVE_LIFE_MS = 620L;
    private static final long HIT_BUBBLE_LIFE_MS = 520L;
    // Avoid a second invocation of the same world pass drawing the wearable twice.
    private static long lastRenderNanos;
    private static int lastRenderTick = Integer.MIN_VALUE;
    private static int lastRenderDeltaBits = Integer.MIN_VALUE;
    // Projectile prediction is CPU-heavy because it raycasts many segments. Rebuild
    // only when the simulation tick changes; draw the cached path on every frame.
    private static net.minecraft.world.World predictionWorld;
    private static long predictionTick = Long.MIN_VALUE;
    private static List<PredictionPath> predictionPaths = List.of();
    // Entity queries are likewise cached per simulation tick instead of repeating
    // broad world scans for every interpolated render frame.
    private static net.minecraft.world.World livingCacheWorld, itemCacheWorld;
    private static long livingCacheTick = Long.MIN_VALUE, itemCacheTick = Long.MIN_VALUE;
    private static net.minecraft.entity.player.PlayerEntity itemCachePlayer;
    private static List<net.minecraft.entity.LivingEntity> cachedLivingTargets = List.of();
    private static List<ItemEntity> cachedDroppedItems = List.of();
    private WorldVisuals() {}

    private static final class HitBubble {
        final double x, y, z;
        final long created;
        HitBubble(double x, double y, double z) { this.x=x; this.y=y; this.z=z; this.created=System.currentTimeMillis(); }
    }

    private static final class PredictionPath {
        final List<Vec3d> points;
        final boolean impact;
        PredictionPath(List<Vec3d> points, boolean impact) {
            this.points = List.copyOf(points);
            this.impact = impact;
        }
    }

    private static final class Wave {
        final double x, y, z;
        final int color, rings;
        final long created;
        final int delay;
        boolean blocks;
        Wave(double x, double y, double z, int color, int rings, int delay) {
            this.x=x; this.y=y; this.z=z; this.color=color; this.rings=rings;
            this.delay=delay; this.created=System.currentTimeMillis();
        }
    }

    public static synchronized void spawnHitBubble(net.minecraft.entity.Entity target) {
        if (target == null) return;
        HIT_BUBBLES.add(new HitBubble(target.getX(), target.getY() + target.getHeight() * .52, target.getZ()));
        while (HIT_BUBBLES.size() > 10) HIT_BUBBLES.remove(0);
    }

    public static synchronized void spawnWave(double x, double y, double z, int color, int rings, int delay) {
        WAVES.add(new Wave(x,y,z,color,Math.max(1,Math.min(3,rings)),Math.max(0,delay)));
        while (WAVES.size() > 12) WAVES.remove(0);
    }

    private static String lastRenderFailure = "";

    /** Keep optional Borsh cosmetics from crashing the entire Minecraft render loop. */
    public static void render(WorldRenderContext context) {
        try {
            renderInternal(context);
        } catch (RuntimeException ex) {
            String failure = ex.getClass().getName() + ": " + String.valueOf(ex.getMessage());
            if (!failure.equals(lastRenderFailure)) {
                lastRenderFailure = failure;
                System.err.println("[BorshVisual] World visuals pass skipped after render error: " + failure);
            }
        }
    }

    private static void renderInternal(WorldRenderContext context) {
        PerformanceOptimizer.frame();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        // EXTREME is intentionally a real render bypass, not only a lower polygon
        // count. Keep the selected imported wearable (the main cosmetic users equip),
        // but skip all other Borsh world passes before buffers and entity lists are touched.
        if (PerformanceOptimizer.extreme() && !ModelCosmetics.isEquipped()) return;
        MatrixStack matrices = context.matrixStack();
        var provider = context.consumers();
        if (matrices == null || provider == null) return;
        Vec3d camera = context.camera().getPos();
        var player = mc.player;
        boolean thirdPerson = context.camera().isThirdPerson();
        float renderDelta = mc.getRenderTickCounter().getTickDelta(true);
        int deltaBits = Float.floatToIntBits(renderDelta);
        long nowNanos = System.nanoTime();
        // AFTER_ENTITIES is a single pass in vanilla. If another registration or
        // compatibility bridge invokes this same pass twice in one frame, ignore
        // the duplicate; never throttle ordinary frames or paused-world redraws.
        if (player.age == lastRenderTick && deltaBits == lastRenderDeltaBits
                && nowNanos - lastRenderNanos < 2_000_000L) return;
        lastRenderTick = player.age;
        lastRenderDeltaBits = deltaBits;
        lastRenderNanos = nowNanos;
        int segments = PerformanceOptimizer.geometryBudget(Config.ON[34] ? 28 : 56);
        matrices.push();
        try {
            matrices.translate(-camera.x, -camera.y, -camera.z);
            // Selected 3D accessory from the launcher catalogue (local player, third person only).
            ModelCosmetics.render(mc, matrices, provider, player, thirdPerson);
            if (PerformanceOptimizer.extreme()) return;
        // A selected catalogue item is the only wearable slot: do not stack the legacy
        // procedural hat, wings, cape or head halo on top of it.
        boolean importedCosmeticEquipped = ModelCosmetics.isEquipped();
        boolean legacyPetEquipped = Borsh.pet > 0;
        boolean legacyEffectEquipped = Borsh.cosmetic > 0;
        boolean legacyWingsEquipped = Cosmetics.wingsEnabled
            && !importedCosmeticEquipped && !legacyPetEquipped && !legacyEffectEquipped;
        boolean wearableSlotOccupied = importedCosmeticEquipped || legacyPetEquipped
            || legacyEffectEquipped || legacyWingsEquipped;
        MatrixStack.Entry entry = matrices.peek();
        VertexConsumer lines = provider.getBuffer(RenderLayer.getLines());
        // Do not request a translucent surface buffer on ordinary frames when the
        // optional weather module is disabled.
        if (WeatherSystem.enabled()) {
            VertexConsumer puddleSurface = provider.getBuffer(RenderLayer.getDebugTriangleFan());
            WeatherSystem.render(mc, matrices, lines, puddleSurface);
        }
        if (thirdPerson && Config.ON[95]) drawWireBox(lines, entry,
            player.getBoundingBox().expand(.055, .025, .055), Config.color(95), 185);
        drawHitBubbles(lines, entry, segments);

        double cosmeticRangeSq = PerformanceOptimizer.cosmeticRenderDistance() * PerformanceOptimizer.cosmeticRenderDistance();
        for (var pl : mc.world.getPlayers()) {
            if (pl != player && pl.squaredDistanceTo(player) > cosmeticRangeSq) continue;
            var an = Emotes.animOf(pl);
            if (an != null && an.type() == 100 && (pl != player || thirdPerson)) drawGuitar(lines, entry, pl, an.weight());
        }
        if (thirdPerson && !wearableSlotOccupied && Config.ON[8]) drawChinaHat(lines, entry, player.getX(), player.getY()+player.getHeight()+.12,
            player.getZ(), player.age, Config.color(8), segments, Config.VAL[8]);
        if (thirdPerson && legacyWingsEquipped) drawWings(lines, entry, player.getX(), player.getY(), player.getZ(),
            player.getYaw(), player.age, Cosmetics.wings, Config.ON[34]);
        if (thirdPerson && !wearableSlotOccupied && Config.ON[75]) drawCape(lines, entry, player.getX(), player.getY(), player.getZ(), player.getYaw(), player.age, Config.color(75));
        if (thirdPerson && !wearableSlotOccupied && Config.ON[58]) drawHeadHalo(lines, entry, player.getX(), player.getY()+player.getHeight()+.28,
            player.getZ(), player.age, Config.color(58), segments);
        if (!wearableSlotOccupied && Config.ON[41]) drawOrbit(lines, entry, player.getX(), player.getY()+.9, player.getZ(), player.age,
            Config.color(41), segments, .72);
        if (!wearableSlotOccupied && Config.ON[70]) drawHalo(lines, entry, player.getX(), player.getY(), player.getZ(), player.age,
            Config.color(70), segments, .55 + Config.VAL[70]*.7);
        if (!wearableSlotOccupied && Config.ON[71]) drawOrbit(lines, entry, player.getX(), player.getY()+.9, player.getZ(), player.age,
            Config.color(71), segments, .42 + Config.VAL[71] * .72);
        float pt = mc.getRenderTickCounter().getTickDelta(true);
        if (Config.ON[82]) { var tg = Modules.espTarget(); if (tg != null) drawTargetEsp(lines, entry, tg, pt, segments); }
        if (Config.ON[83]) drawPredictions(mc, lines, entry);
        if (Config.ON[85]) drawHitboxCorners(mc, lines, entry, player, pt);
        if (Config.ON[86]) drawBlockOverlay(mc, lines, entry);
        // The most expensive decorative world effects are omitted only in the
        // explicitly selected EXTREME profile; normal profiles preserve them.
        if (!PerformanceOptimizer.extreme()) drawWaves(lines, entry, segments);
        if (Config.ON[72] || Config.ON[73]) drawPlayerOverlays(mc, lines, entry, player);
        if (Config.ON[74]) drawDroppedItems(mc, lines, entry, player);
        if (!PerformanceOptimizer.extreme()) drawPartyMarkers(mc, lines, entry);
        if (Config.ON[77] && !PerformanceOptimizer.extreme()) drawGraffiti(lines, entry, mc.world.getRegistryKey().getValue().toString());

        // Render equipment advertised by online Borsh friends (their client publishes the state via Firebase).
        if (!PerformanceOptimizer.extreme()) for (var other : mc.world.getPlayers()) {
            if (other == player || !other.isAlive() || other.squaredDistanceTo(player) > cosmeticRangeSq) continue;
            Emotes.RemoteStyle style = Emotes.remoteStyle(other);
            if (style == null || !Emotes.remoteVisible(other)) continue;
            if (style.hat()) drawChinaHat(lines, entry, other.getX(), other.getY()+other.getHeight()+.12,
                other.getZ(), other.age, 0xFFFF8B91, segments, .5f);
            if (style.wingsEnabled()) drawWings(lines, entry, other.getX(), other.getY(), other.getZ(),
                other.getYaw(), other.age, style.wings(), Config.ON[34]);
            if (style.cape()) drawCape(lines, entry, other.getX(), other.getY(), other.getZ(), other.getYaw(), other.age, 0xFFFF8C92);
            if (style.headHalo()) drawHeadHalo(lines, entry, other.getX(), other.getY()+other.getHeight()+.28,
                other.getZ(), other.age, 0xFFFF8B91, segments);
            if (style.halo()) drawHalo(lines, entry, other.getX(), other.getY(), other.getZ(), other.age,
                0xFFFF8B91, segments, .55);
            if (style.orbit()) drawOrbit(lines, entry, other.getX(), other.getY()+.9, other.getZ(), other.age,
                0xFFFF8B91, segments, .62);
        }
        } finally {
            matrices.pop();
        }
    }


    /** Procedural flowing cape made only from original line geometry; no copied cosmetic assets. */
    private static void drawCape(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                 float yaw, int age, int color) {
        double a = Math.toRadians(yaw);
        double backX = Math.sin(a), backZ = -Math.cos(a);
        double sideX = Math.cos(a), sideZ = Math.sin(a);
        final int columns = 6, rows = 6;
        double[][][] p = new double[rows + 1][columns + 1][3];
        for (int r = 0; r <= rows; r++) {
            double v = r / (double) rows;
            for (int c = 0; c <= columns; c++) {
                double u = c / (double) columns - .5;
                double flutter = Math.sin(age * .10 + c * .72 + r * .38) * (.025 + .075 * v);
                double sway = Math.sin(age * .045 + r * .5) * .035 * v;
                p[r][c][0] = x + backX * (.17 + v * (.20 + flutter)) + sideX * u * (.42 + .08 * v) + sideX * sway;
                p[r][c][1] = y + 1.52 - v * 1.13 + Math.sin(age * .09 + c * .6) * .018 * v;
                p[r][c][2] = z + backZ * (.17 + v * (.20 + flutter)) + sideZ * u * (.42 + .08 * v) + sideZ * sway;
            }
        }
        for (int r = 0; r <= rows; r++) for (int c = 0; c <= columns; c++) {
            int shade = rotateColor(color, (c - columns / 2.0) * .055);
            if (c < columns) line(out, e, p[r][c][0],p[r][c][1],p[r][c][2],p[r][c+1][0],p[r][c+1][1],p[r][c+1][2],withAlpha(shade, 175));
            if (r < rows) line(out, e, p[r][c][0],p[r][c][1],p[r][c][2],p[r+1][c][0],p[r+1][c][1],p[r+1][c][2],withAlpha(shade, 140));
        }
        for (int c = 0; c < columns; c++) line(out,e,p[rows][c][0],p[rows][c][1],p[rows][c][2],p[rows][c+1][0],p[rows][c+1][1],p[rows][c+1][2],withAlpha(0xFFFFFFFF,185));
    }

    private static void drawGraffiti(VertexConsumer out, MatrixStack.Entry e, String dimension) {
        long now = System.currentTimeMillis();
        int[] palette = {0xFFFF8C92,0xFFFF8389,0xFFFF626A,0xFFFFC46B};
        for (Emotes.GraffitiStamp stamp : Emotes.graffitiStamps()) {
            if (!dimension.equals(stamp.dimension())) continue;
            double nx=0,ny=0,nz=0, ux=1,uy=0,uz=0,vx=0,vy=1,vz=0;
            Direction face=Direction.byId(stamp.face()); nx=face.getOffsetX(); ny=face.getOffsetY(); nz=face.getOffsetZ();
            if (face==Direction.UP || face==Direction.DOWN) { ux=1;uy=0;uz=0; vx=0;vy=0;vz=1; }
            else if (face==Direction.EAST || face==Direction.WEST) { ux=0;uy=0;uz=1; vx=0;vy=1;vz=0; }
            double cx=stamp.x()+.5+nx*.506, cy=stamp.y()+.5+ny*.506, cz=stamp.z()+.5+nz*.506;
            int color=palette[Math.floorMod(stamp.style(),palette.length)];
            double fade=Math.max(.2,1.0-(now-stamp.stamp())/(15.0*60_000.0));
            int alpha=(int)(220*fade);
            // Freeze the surface origin and basis before capturing them in the lambda.
            // The basis vectors are adjusted above for the block face, so local copies
            // are required to satisfy Java's effectively-final lambda rule.
            final double fx = cx, fy = cy, fz = cz;
            final double fux = ux, fuy = uy, fuz = uz;
            final double fvx = vx, fvy = vy, fvz = vz;
            java.util.function.BiFunction<Double,Double,double[]> pt = (u, v) ->
                    new double[]{fx + fux * u + fvx * v,
                                 fy + fuy * u + fvy * v,
                                 fz + fuz * u + fvz * v};
            if (stamp.style()==0) {
                double[] prev=null;
                for(int i=0;i<=10;i++){double ang=Math.PI*2*i/10.0, rad=i%2==0?.22:.09;double[] q=pt.apply(Math.cos(ang)*rad,Math.sin(ang)*rad);if(prev!=null)line(out,e,prev[0],prev[1],prev[2],q[0],q[1],q[2],withAlpha(color,alpha));prev=q;}
            } else if (stamp.style()==1) {
                double[][] heart={{0,-.20},{-.18,-.04},{-.20,.08},{-.13,.19},{0,.09},{.13,.19},{.20,.08},{.18,-.04},{0,-.20}};
                for(int i=1;i<heart.length;i++){double[] a=pt.apply(heart[i-1][0],heart[i-1][1]),b=pt.apply(heart[i][0],heart[i][1]);line(out,e,a[0],a[1],a[2],b[0],b[1],b[2],withAlpha(color,alpha));}
            } else if (stamp.style()==2) {
                double[][] bolt={{.08,.22},{-.08,.02},{.06,.02},{-.08,-.22}};
                for(int i=1;i<bolt.length;i++){double[] a=pt.apply(bolt[i-1][0],bolt[i-1][1]),b=pt.apply(bolt[i][0],bolt[i][1]);line(out,e,a[0],a[1],a[2],b[0],b[1],b[2],withAlpha(color,alpha));}
            } else {
                double[] a=pt.apply(-.18,0.0), b=pt.apply(.18,0.0), c=pt.apply(0.0,-.18), d=pt.apply(0.0,.18);
                line(out,e,a[0],a[1],a[2],b[0],b[1],b[2],withAlpha(color,alpha));
                line(out,e,c[0],c[1],c[2],d[0],d[1],d[2],withAlpha(color,alpha));
                double[] p0=pt.apply(0.0,.22),p1=pt.apply(.16,0.0),p2=pt.apply(0.0,-.22),p3=pt.apply(-.16,0.0);
                line(out,e,p0[0],p0[1],p0[2],p1[0],p1[1],p1[2],withAlpha(color,alpha));
                line(out,e,p1[0],p1[1],p1[2],p2[0],p2[1],p2[2],withAlpha(color,alpha));
                line(out,e,p2[0],p2[1],p2[2],p3[0],p3[1],p3[2],withAlpha(color,alpha));
                line(out,e,p3[0],p3[1],p3[2],p0[0],p0[1],p0[2],withAlpha(color,alpha));
            }
        }
    }

    private static void drawPartyMarkers(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e) {
        String dimension = mc.world.getRegistryKey().getValue().toString();
        long now = System.currentTimeMillis();
        for (Party.Marker marker : Party.markers(dimension)) {
            double x = marker.x(), y = marker.y(), z = marker.z();
            double pulse = .48 + Math.sin(now * .006) * .06;
            int color = marker.local() ? 0xFFFF8C92 : 0xFFFF666D;
            circle(out, e, x, y + .035, z, pulse, 32, color, 220, now * .0008);
            circle(out, e, x, y + .045, z, pulse * .62, 24, 0xFFFFFFFF, 150, -now * .0011);
            line(out, e, x, y + .05, z, x, y + 2.45, z, withAlpha(color, 190));
            line(out, e, x - .18, y + .18, z, x + .18, y + .18, z, withAlpha(color, 210));
            line(out, e, x, y + .18, z - .18, x, y + .18, z + .18, withAlpha(color, 210));
            double topY = y + 2.35 + Math.sin(now * .004) * .08;
            circle(out, e, x, topY, z, .16, 16, color, 230, now * .0015);
            if (Config.ON[88]) {
                double hgt = 3 + Config.VAL[88] * 40, spin = now * .0012;
                for (int k = 0; k < 4; k++) {
                    double a = spin + k * Math.PI / 2, bx = x + Math.cos(a) * .22, bz = z + Math.sin(a) * .22;
                    line(out, e, bx, y, bz, bx, y + hgt, bz, withAlpha(color, 150));
                }
                for (int k = 1; k <= 8; k++) {
                    double yy = y + ((now * .0002 + k / 8.0) % 1.0) * hgt, rr = .22 + .1 * Math.sin(now * .003 + k);
                    circle(out, e, x, yy, z, rr, 16, 0xFFFFFFFF, (int) (160 * (1 - (yy - y) / hgt)), spin * 2);
                }
            }
        }
    }

    private static void refreshLivingTargetCache(MinecraftClient mc, net.minecraft.entity.player.PlayerEntity self) {
        long tick = mc.world.getTime();
        if (livingCacheWorld == mc.world && livingCacheTick == tick) return;
        livingCacheWorld = mc.world;
        livingCacheTick = tick;
        List<net.minecraft.entity.LivingEntity> living = new ArrayList<>();
        for (var entity : mc.world.getEntities()) {
            if (entity instanceof net.minecraft.entity.LivingEntity target && target != self && target.isAlive()
                    && target.squaredDistanceTo(self) <= 48.0 * 48.0) living.add(target);
        }
        cachedLivingTargets = List.copyOf(living);
    }

    private static void refreshDroppedItemCache(MinecraftClient mc, net.minecraft.entity.player.PlayerEntity self) {
        long tick = mc.world.getTime();
        if (itemCacheWorld == mc.world && itemCacheTick == tick && itemCachePlayer == self) return;
        itemCacheWorld = mc.world;
        itemCacheTick = tick;
        itemCachePlayer = self;
        double itemRange = 16.0 + Config.VAL[72] * 64.0;
        var area = self.getBoundingBox().expand(itemRange);
        cachedDroppedItems = List.copyOf(mc.world.getEntitiesByClass(ItemEntity.class, area, ItemEntity::isAlive));
    }

    private static void drawPlayerOverlays(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e,
                                           net.minecraft.entity.player.PlayerEntity self) {
        double range = 16.0 + Config.VAL[72] * 64.0;
        double maxSq = range * range;
        for (var other : mc.world.getPlayers()) {
            if (other == self || !other.isAlive() || other.isSpectator() || self.squaredDistanceTo(other) > maxSq) continue;
            int color = Config.color(72);
            if (Config.ON[72]) {
                line(out, e, 0, 0, 0, other.getX(), other.getY() + other.getHeight() * .62, other.getZ(),
                    withAlpha(color, 190));
            }
            if (Config.ON[73]) drawWireBox(out, e, other.getBoundingBox(), Config.color(73), 205);
        }
    }

    private static void drawDroppedItems(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e,
                                         net.minecraft.entity.player.PlayerEntity self) {
        refreshDroppedItemCache(mc, self);
        int count = 0, maxItems = PerformanceOptimizer.entityBudget(40);
        for (ItemEntity item : cachedDroppedItems) {
            if (count++ >= maxItems) break;
            double x = item.getX(), y = item.getY() + .12, z = item.getZ();
            double pulse = .22 + Math.sin(item.age * .12) * .035;
            int color = Config.color(74);
            for (int i = 0; i < 4; i++) {
                double a = Math.PI * .5 * i + item.age * .018;
                double ax = x + Math.cos(a) * pulse, az = z + Math.sin(a) * pulse;
                double bx = x + Math.cos(a + Math.PI * .5) * pulse, bz = z + Math.sin(a + Math.PI * .5) * pulse;
                line(out, e, ax, y, az, bx, y + .24, bz, withAlpha(color, 210));
            }
            circle(out, e, x, y, z, pulse, 16, color, 150, item.age * .012);
        }
    }

    private static void drawWireBox(VertexConsumer out, MatrixStack.Entry e, net.minecraft.util.math.Box box,
                                    int color, int alpha) {
        double x0=box.minX, y0=box.minY, z0=box.minZ, x1=box.maxX, y1=box.maxY, z1=box.maxZ;
        double[][] p={{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1},
                      {x0,y1,z0},{x1,y1,z0},{x1,y1,z1},{x0,y1,z1}};
        int[][] edges={{0,1},{1,2},{2,3},{3,0},{4,5},{5,6},{6,7},{7,4},{0,4},{1,5},{2,6},{3,7}};
        for (int[] edge : edges) {
            double[] a=p[edge[0]], b=p[edge[1]];
            line(out,e,a[0],a[1],a[2],b[0],b[1],b[2],withAlpha(color,alpha));
        }
    }

    private static void drawChinaHat(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                     int age, int color, int segments, float scale) {
        double radius = (.92 + Math.sin(age*.055)*.025) * (.72 + scale*.62);
        double height = .46 * (.8 + scale*.4);
        double rotation = age*.012;
        // Four concentric circular contours and radial ribs make a real wireframe cone mesh.
        for (int layer=0; layer<=4; layer++) {
            double t = layer/4.0, r = radius*t, yy = y + height*(1-t);
            circle(out,e,x,yy,z,r,segments,rotateColor(color,layer*.045),215-layer*18,rotation);
        }
        int spokes = Config.ON[34] ? 14 : 28;
        for(int i=0;i<spokes;i++) {
            double a=rotation+Math.PI*2*i/spokes;
            double bx=x+Math.cos(a)*radius, bz=z+Math.sin(a)*radius;
            line(out,e,x,y+height,z,bx,y,bz,withAlpha(color,205));
            double middleX=x+Math.cos(a)*radius*.55, middleZ=z+Math.sin(a)*radius*.55;
            line(out,e,middleX,y+height*.45,middleZ,bx,y,bz,withAlpha(color,120));
        }
        circle(out,e,x,y+.012,z,radius*1.04,segments,withAlpha(0xFFFFFFFF,115),115,rotation);
        circle(out,e,x,y+.004,z,radius*1.12,segments,color,60,-rotation);
        for (int i=0;i<6;i++) {
            double a=rotation*3+Math.PI*2*i/6, px=x+Math.cos(a)*radius*1.08, pz=z+Math.sin(a)*radius*1.08;
            double sp=.025+.015*Math.sin(age*.2+i);
            line(out,e,px-sp,y+.02,pz,px+sp,y+.02,pz,withAlpha(0xFFFFFF,230));
            line(out,e,px,y+.02-sp,pz,px,y+.02+sp,pz,withAlpha(0xFFFFFF,230));
        }
        line(out,e,x,y+height,z,x,y+height+.08+Math.sin(age*.1)*.02,z,withAlpha(0xFFFFFF,230));
    }

    private static void drawWings(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                  float yaw, int age, int style, boolean smooth) {
        double flap=Math.sin(age*.20)*.20;
        double spread=.78+flap;
        double yr=Math.toRadians(yaw);
        double rx=Math.cos(yr), rz=-Math.sin(yr);
        double bx=-Math.sin(yr), bz=-Math.cos(yr);
        double rootX=x+bx*.22, rootY=y+1.18, rootZ=z+bz*.22;
        int color=style==2?0xFF6F4446:style==1?0xFFFF8B91:0xFFF5747A;
        for(int side:new int[]{-1,1}) {
            double[][] pts={
                {0,0,0},{.22,.18,.02},{.48,.35,.035},{.78*spread,.20,.02},
                {.72*spread,-.08,-.02},{.57*spread,.025,-.04},{.43*spread,-.24,-.02},
                {.25*spread,-.10,.015},{0,0,0}
            };
            for(int i=0;i<pts.length-1;i++) {
                double[] a=pts[i], b=pts[i+1];
                line(out,e,rootX+rx*side*a[0],rootY+a[1],rootZ+rz*side*a[0]+bz*a[2],
                    rootX+rx*side*b[0],rootY+b[1],rootZ+rz*side*b[0]+bz*b[2],withAlpha(color,210));
            }
            int ribs=smooth?3:6;
            for(int i=1;i<=ribs;i++) {
                double f=i/(double)(ribs+1), wingX=.78*spread*f;
                double wingY=.20+Math.sin(f*Math.PI)*.11;
                line(out,e,rootX,rootY,rootZ,rootX+rx*side*wingX,rootY+wingY,rootZ+rz*side*wingX+bz*.02,
                    withAlpha(color,150));
            }
            // A second inner contour gives the silhouette depth instead of a dotted particle outline.
            line(out,e,rootX+rx*side*.18,rootY+.03,rootZ+bz*.05,
                rootX+rx*side*.54*spread,rootY-.03,rootZ+rz*side*.54*spread+bz*.03,withAlpha(0xFFFFFFFF,85));
        }
    }

    private static void drawHeadHalo(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                     int age, int color, int segments) {
        double pulse=1+Math.sin(age*.08)*.07;
        circle(out,e,x,y,z,.34*pulse,segments,color,210,age*.012);
        circle(out,e,x,y+.035,z,.26*pulse,segments,withAlpha(0xFFFFFFFF,145),145,-age*.018);
    }

    private static void drawHalo(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                 int age, int color, int segments, double radius) {
        double pulse=radius+Math.sin(age*.065)*.035;
        circle(out,e,x,y+.08,z,pulse,segments,color,190,age*.009);
        circle(out,e,x,y+1.25,z,pulse*.68,segments,withAlpha(color,125),125,-age*.012);
        for(int i=0;i<8;i++) {
            double a=age*.012+Math.PI*2*i/8;
            double px=x+Math.cos(a)*pulse, pz=z+Math.sin(a)*pulse;
            line(out,e,px,y+.08,pz,x+Math.cos(a)*pulse*.68,y+1.25,z+Math.sin(a)*pulse*.68,withAlpha(color,90));
        }
    }

    private static void drawOrbit(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                                  int age, int color, int segments, double radius) {
        int count=Math.max(24,segments);
        double rotation=age*.016;
        for(int layer=0;layer<3;layer++) {
            double tilt=(layer-1)*.52;
            double layerRadius=radius+layer*.08;
            double previousX=0,previousY=0,previousZ=0;
            for(int i=0;i<=count;i++) {
                double a=rotation+Math.PI*2*i/count;
                double xx=Math.cos(a)*layerRadius;
                double zz=Math.sin(a)*layerRadius;
                double yy=Math.sin(a)*tilt*.62;
                if(i>0) line(out,e,x+previousX,y+previousY,z+previousZ,x+xx,y+yy,z+zz,withAlpha(color,layer==1?180:115));
                previousX=xx;previousY=yy;previousZ=zz;
            }
        }
    }

    public static synchronized void spawnBlockWave(double x, double y, double z, int color) {
        Wave w = new Wave(x, y, z, color, 1, 0); w.blocks = true;
        WAVES.add(w);
        while (WAVES.size() > 12) WAVES.remove(0);
    }

    /** Block Wave: ring of block-aligned wire cells that rises and fades as it spreads out. */
    private static void blockWave(VertexConsumer out, MatrixStack.Entry e, Wave w, double t) {
        double radius = .5 + t * (2.2 + Config.VAL[81] * 4.0);
        int cx = (int) Math.floor(w.x), cz = (int) Math.floor(w.z);
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double d = Math.hypot(cx + dx + .5 - w.x, cz + dz + .5 - w.z);
            double k = Math.abs(d - radius);
            if (k > .75) continue;
            double hgt = .05 + .3 * Math.cos(k / .75 * Math.PI / 2) * (1 - t);
            int alpha = (int) (230 * (1 - t) * (1 - k / .75 * .6));
            drawWireBox(out, e, new net.minecraft.util.math.Box(cx + dx + .04, w.y, cz + dz + .04,
                cx + dx + .96, w.y + hgt, cz + dz + .96), w.color, alpha);
        }
    }

    /** Hitbox Customizer: only the corners of entity hitboxes. */
    private static void drawHitboxCorners(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e, net.minecraft.entity.Entity self, float pt) {
        refreshLivingTargetCache(mc, mc.player);
        int col = withAlpha(Config.color(85), 235), n = 0;
        int maxEntities = PerformanceOptimizer.entityBudget(64);
        for (var en : cachedLivingTargets) {
            if (++n > maxEntities) break;
            var b = en.getBoundingBox().offset(
                net.minecraft.util.math.MathHelper.lerp(pt, en.prevX, en.getX()) - en.getX(),
                net.minecraft.util.math.MathHelper.lerp(pt, en.prevY, en.getY()) - en.getY(),
                net.minecraft.util.math.MathHelper.lerp(pt, en.prevZ, en.getZ()) - en.getZ());
            double l = .1 + Config.VAL[85] * .3;
            double cx = Math.min(l, (b.maxX - b.minX) / 2), cy = Math.min(l * 1.4, (b.maxY - b.minY) / 2), cz = Math.min(l, (b.maxZ - b.minZ) / 2);
            for (int sx = 0; sx < 2; sx++) for (int sy = 0; sy < 2; sy++) for (int sz = 0; sz < 2; sz++) {
                double x = sx == 0 ? b.minX : b.maxX, y = sy == 0 ? b.minY : b.maxY, z = sz == 0 ? b.minZ : b.maxZ;
                double dx = sx == 0 ? cx : -cx, dy = sy == 0 ? cy : -cy, dz = sz == 0 ? cz : -cz;
                line(out, e, x, y, z, x + dx, y, z, col);
                line(out, e, x, y, z, x, y + dy, z, col);
                line(out, e, x, y, z, x, y, z + dz, col);
            }
        }
    }

    /** Block Overlay: animated gradient outline on the block you look at, adjustable expansion. */
    private static void drawBlockOverlay(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e) {
        if (!(mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult bhr)
            || bhr.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) return;
        var pos = bhr.getBlockPos();
        var shape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
        net.minecraft.util.math.Box box = shape.isEmpty() ? new net.minecraft.util.math.Box(pos) : shape.getBoundingBox().offset(pos);
        box = box.expand(.003 + Config.VAL[86] * .06);
        long now = System.currentTimeMillis();
        int c1 = Config.color(86);
        double x0 = box.minX, y0 = box.minY, z0 = box.minZ, x1 = box.maxX, y1 = box.maxY, z1 = box.maxZ;
        double[][] p = {{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1},{x0,y1,z0},{x1,y1,z0},{x1,y1,z1},{x0,y1,z1}};
        int[][] edges = {{0,1},{1,2},{2,3},{3,0},{4,5},{5,6},{6,7},{7,4},{0,4},{1,5},{2,6},{3,7}};
        for (int i = 0; i < edges.length; i++) {
            float t = (float) ((Math.sin(now * .004 + i * .55) + 1) / 2);
            int col = withAlpha(Draw.mix(c1, 0xFFFFFF, t * .8f) & 0xFFFFFF, 150 + (int) (t * 100));
            double[] a = p[edges[i][0]], b = p[edges[i][1]];
            line(out, e, a[0], a[1], a[2], b[0], b[1], b[2], col);
        }
        line(out, e, x0, y1, z0, x1, y1, z1, withAlpha(c1, 60));
        line(out, e, x1, y1, z0, x0, y1, z1, withAlpha(c1, 60));
    }

    private static double espPhase;
    private static long lastEsp;

    private static void diamond(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z, double s, int color) {
        double[][] q = {{s,0,0},{0,0,s},{-s,0,0},{0,0,-s}};
        for (int i = 0; i < 4; i++) {
            double[] a = q[i], b = q[(i + 1) % 4];
            line(out, e, x + a[0], y, z + a[2], x + b[0], y, z + b[2], color);
            line(out, e, x, y + s * 1.5, z, x + a[0], y, z + a[2], color);
            line(out, e, x, y - s * 1.5, z, x + a[0], y, z + a[2], color);
        }
    }

    /** Target ESP, Orbit mode: three diamonds with trails orbit the target; faster and white when it gets hit. */
    private static void drawTargetEsp(VertexConsumer out, MatrixStack.Entry e, net.minecraft.entity.LivingEntity t, float pt, int segments) {
        double x = net.minecraft.util.math.MathHelper.lerp(pt, t.prevX, t.getX());
        double y = net.minecraft.util.math.MathHelper.lerp(pt, t.prevY, t.getY());
        double z = net.minecraft.util.math.MathHelper.lerp(pt, t.prevZ, t.getZ());
        long now = System.currentTimeMillis();
        double dt = Math.min(.1, (now - lastEsp) / 1000.0); lastEsp = now;
        boolean hit = t.hurtTime > 0;
        espPhase += dt * (hit ? 9.0 : 3.0) * (.5 + Config.VAL[82]);
        int base = Config.color(82);
        int col = hit ? Draw.mix(base, 0xFFFFFF, .75f) & 0xFFFFFF : base;
        double r = t.getWidth() * .5 + .45, h = t.getHeight();
        circle(out, e, x, y + .02, z, r * .9, segments, col, 110, espPhase * .3);
        for (int k = 0; k < 3; k++) {
            double prevX = 0, prevY = 0, prevZ = 0;
            for (int j = 0; j <= 12; j++) {
                double a = espPhase + k * Math.PI * 2 / 3 - j * .09;
                double px = x + Math.cos(a) * r, pz = z + Math.sin(a) * r;
                double py = y + h * (.5 + .42 * Math.sin(espPhase * .7 + k * 2.1 - j * .06));
                if (j == 0) diamond(out, e, px, py, pz, .09, withAlpha(col, 235));
                else line(out, e, prevX, prevY, prevZ, px, py, pz, withAlpha(col, 190 - j * 14));
                prevX = px; prevY = py; prevZ = pz;
            }
        }
    }

    /** Predictions: raycast once per game tick, draw cached paths on each render frame. */
    private static void drawPredictions(MinecraftClient mc, VertexConsumer out, MatrixStack.Entry e) {
        long tick = mc.world.getTime();
        if (predictionWorld != mc.world || predictionTick != tick) rebuildPredictionPaths(mc, tick);
        int col = Config.color(83);
        for (PredictionPath path : predictionPaths) {
            List<Vec3d> points = path.points;
            for (int i = 1; i < points.size(); i++) {
                Vec3d a = points.get(i - 1), b = points.get(i);
                line(out, e, a.x, a.y, a.z, b.x, b.y, b.z, withAlpha(col, Math.max(18, 230 - i * 2)));
            }
            if (path.impact && !points.isEmpty()) {
                Vec3d hit = points.get(points.size() - 1);
                circle(out, e, hit.x, hit.y + .02, hit.z, .4, 20, col, 220, 0);
                drawWireBox(out, e, new net.minecraft.util.math.Box(hit.x - .25, hit.y, hit.z - .25,
                    hit.x + .25, hit.y + .5, hit.z + .25), col, 200);
            }
        }
    }

    private static void rebuildPredictionPaths(MinecraftClient mc, long tick) {
        predictionWorld = mc.world;
        predictionTick = tick;
        List<PredictionPath> rebuilt = new ArrayList<>();
        int count = 0, maxPearls = PerformanceOptimizer.entityBudget(8);
        for (var entity : mc.world.getEntities()) {
            if (!(entity instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity)) continue;
            if (++count > maxPearls) break;
            rebuilt.add(calculateTrajectory(mc, entity, entity.getPos(), entity.getVelocity()));
        }
        var player = mc.player;
        var held = player.getMainHandStack();
        if (held.isOf(net.minecraft.item.Items.ENDER_PEARL) || held.isOf(net.minecraft.item.Items.SNOWBALL)
                || held.isOf(net.minecraft.item.Items.EGG)) {
            Vec3d direction = Vec3d.fromPolar(player.getPitch(), player.getYaw()).normalize();
            Vec3d velocity = player.getVelocity();
            rebuilt.add(calculateTrajectory(mc, player, player.getEyePos().subtract(0, .1, 0),
                direction.multiply(1.5).add(velocity.x, player.isOnGround() ? 0 : velocity.y, velocity.z)));
        }
        predictionPaths = List.copyOf(rebuilt);
    }

    private static PredictionPath calculateTrajectory(MinecraftClient mc, net.minecraft.entity.Entity source,
                                                       Vec3d start, Vec3d velocity) {
        List<Vec3d> points = new ArrayList<>();
        Vec3d pos = start, vel = velocity;
        points.add(pos);
        int steps = PerformanceOptimizer.predictionSteps(120);
        for (int i = 0; i < steps; i++) {
            Vec3d next = pos.add(vel);
            var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(pos, next,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, source));
            boolean impact = hit.getType() != net.minecraft.util.hit.HitResult.Type.MISS;
            pos = impact ? hit.getPos() : next;
            points.add(pos);
            if (impact || pos.y < mc.world.getBottomY() - 10) return new PredictionPath(points, impact);
            vel = vel.multiply(.99).add(0, -.03, 0);
        }
        return new PredictionPath(points, false);
    }

    private static void drawHitBubbles(VertexConsumer out, MatrixStack.Entry e, int segments) {
        long now = System.currentTimeMillis();
        synchronized (WorldVisuals.class) {
            Iterator<HitBubble> it = HIT_BUBBLES.iterator();
            while (it.hasNext()) {
                HitBubble hit = it.next();
                long age = now - hit.created;
                if (age >= HIT_BUBBLE_LIFE_MS) { it.remove(); continue; }
                double t = age / (double) HIT_BUBBLE_LIFE_MS;
                double radius = .16 + t * .62;
                int alpha = (int)(210 * (1.0 - t));
                int color = withAlpha(Config.color(96), alpha);
                circle(out, e, hit.x, hit.y, hit.z, radius, Math.max(12, segments / 2), color, alpha, age * .002);
                // Two meridians turn the ring into a spherical impact bubble.
                for (int plane = 0; plane < 2; plane++) {
                    double lastA = 0;
                    double lx = hit.x + (plane == 0 ? Math.cos(lastA) * radius : 0);
                    double ly = hit.y + (plane == 0 ? 0 : Math.cos(lastA) * radius);
                    double lz = hit.z + Math.sin(lastA) * radius;
                    for (int k = 1; k <= 18; k++) {
                        double a = Math.PI * 2 * k / 18 + age * .0015;
                        double nx = hit.x + (plane == 0 ? Math.cos(a) * radius : 0);
                        double ny = hit.y + (plane == 0 ? 0 : Math.cos(a) * radius);
                        double nz = hit.z + Math.sin(a) * radius;
                        line(out, e, lx, ly, lz, nx, ny, nz, color);
                        lx = nx; ly = ny; lz = nz;
                    }
                }
            }
        }
    }

    private static void drawWaves(VertexConsumer out, MatrixStack.Entry e, int segments) {
        long now=System.currentTimeMillis();
        synchronized (WorldVisuals.class) {
            Iterator<Wave> it=WAVES.iterator();
            while(it.hasNext()) {
                Wave wave=it.next();
                long age=now-wave.created-wave.delay;
                if(age<0) continue;
                if(age>WAVE_LIFE_MS) { it.remove(); continue; }
                double t=age/(double)WAVE_LIFE_MS;
                if(wave.blocks) { blockWave(out,e,wave,t); continue; }
                double radius=.25+t*(1.15+(wave.rings-1)*.25);
                int alpha=(int)(220*(1-t));
                for(int r=0;r<wave.rings;r++) {
                    double offset=r*.13;
                    circle(out,e,wave.x,wave.y+.003+r*.001,wave.z,radius-offset,segments,
                        withAlpha(wave.color,Math.max(0,alpha-r*35)),alpha-r*35,age*.002*(r%2==0?1:-1));
                }
                if(wave.rings>1 && t<.7) {
                    int rays=Config.ON[34]?8:16;
                    for(int i=0;i<rays;i++) {
                        double a=Math.PI*2*i/rays+age*.001;
                        line(out,e,wave.x+Math.cos(a)*radius*.78,wave.y+.004,wave.z+Math.sin(a)*radius*.78,
                            wave.x+Math.cos(a)*radius,wave.y+.004,wave.z+Math.sin(a)*radius,withAlpha(wave.color,alpha/2));
                    }
                }
            }
        }
    }

    private static void circle(VertexConsumer out, MatrixStack.Entry e, double x, double y, double z,
                               double radius, int segments, int color, int alpha, double rotation) {
        if(radius<=0 || alpha<=0) return;
        double lastX=x+Math.cos(rotation)*radius, lastZ=z+Math.sin(rotation)*radius;
        for(int i=1;i<=segments;i++) {
            double a=rotation+Math.PI*2*i/segments;
            double nextX=x+Math.cos(a)*radius, nextZ=z+Math.sin(a)*radius;
            line(out,e,lastX,y,lastZ,nextX,y,nextZ,withAlpha(color,alpha));
            lastX=nextX;lastZ=nextZ;
        }
    }

    private static void ellipse(VertexConsumer out, MatrixStack.Entry e, double cx, double cy, double cz,
                                double ax, double ay, double az, double px, double py, double pz, double ra, double rp, int color) {
        double lx = cx + ax * ra, ly = cy + ay * ra, lz = cz + az * ra;
        for (int i = 1; i <= 20; i++) {
            double t = Math.PI * 2 * i / 20, c = Math.cos(t) * ra, s = Math.sin(t) * rp;
            double nx = cx + ax * c + px * s, ny = cy + ay * c + py * s, nz = cz + az * c + pz * s;
            line(out, e, lx, ly, lz, nx, ny, nz, color);
            lx = nx; ly = ny; lz = nz;
        }
    }

    /** Гитара из линий перед игроком, который играет роль гитариста в «Концерте». */
    private static void drawGuitar(VertexConsumer out, MatrixStack.Entry e, net.minecraft.entity.player.PlayerEntity p, float w) {
        if (w < .2f) return;
        double yaw = Math.toRadians(p.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double cx = p.getX() + fx * .42 + rx * .04, cy = p.getY() + .95, cz = p.getZ() + fz * .42 + rz * .04;
        double Ax = rx * -.8, Ay = .6, Az = rz * -.8, Px = rx * .6, Py = .8, Pz = rz * .6;
        int wood = withAlpha(0xC77B30, 235), light = withAlpha(0xF3D9A4, 220), str = withAlpha(0xFFFFFF, 190);
        ellipse(out, e, cx - Ax * .12, cy - Ay * .12, cz - Az * .12, Ax, Ay, Az, Px, Py, Pz, .20, .17, wood);
        ellipse(out, e, cx + Ax * .14, cy + Ay * .14, cz + Az * .14, Ax, Ay, Az, Px, Py, Pz, .14, .12, wood);
        ellipse(out, e, cx - Ax * .02, cy - Ay * .02, cz - Az * .02, Ax, Ay, Az, Px, Py, Pz, .06, .06, light);
        for (int s = -1; s <= 1; s += 2) {
            line(out, e, cx + Ax * .26 + Px * .025 * s, cy + Ay * .26 + Py * .025 * s, cz + Az * .26 + Pz * .025 * s,
                cx + Ax * .86 + Px * .025 * s, cy + Ay * .86 + Py * .025 * s, cz + Az * .86 + Pz * .025 * s, light);
            line(out, e, cx + Ax * .86 + Px * .04 * s, cy + Ay * .86 + Py * .04 * s, cz + Az * .86 + Pz * .04 * s,
                cx + Ax * .97 + Px * .04 * s, cy + Ay * .97 + Py * .04 * s, cz + Az * .97 + Pz * .04 * s, wood);
            line(out, e, cx - Ax * .14 + Px * .012 * s, cy - Ay * .14 + Py * .012 * s, cz - Az * .14 + Pz * .012 * s,
                cx + Ax * .9 + Px * .012 * s, cy + Ay * .9 + Py * .012 * s, cz + Az * .9 + Pz * .012 * s, str);
        }
        line(out, e, cx + Ax * .86 - Px * .04, cy + Ay * .86 - Py * .04, cz + Az * .86 - Pz * .04,
            cx + Ax * .86 + Px * .04, cy + Ay * .86 + Py * .04, cz + Az * .86 + Pz * .04, wood);
        line(out, e, cx + Ax * .97 - Px * .04, cy + Ay * .97 - Py * .04, cz + Az * .97 - Pz * .04,
            cx + Ax * .97 + Px * .04, cy + Ay * .97 + Py * .04, cz + Az * .97 + Pz * .04, wood);
    }

    private static void line(VertexConsumer out, MatrixStack.Entry e, double x1,double y1,double z1,
                             double x2,double y2,double z2,int color) {
        int a=(color>>>24)&255, r=(color>>>16)&255, g=(color>>>8)&255, b=color&255;
        out.vertex(e,(float)x1,(float)y1,(float)z1).color(r,g,b,a).normal(e,0,1,0);
        out.vertex(e,(float)x2,(float)y2,(float)z2).color(r,g,b,a).normal(e,0,1,0);
    }

    private static int withAlpha(int rgb,int alpha) { return (Math.max(0,Math.min(255,alpha))<<24)|(rgb&0xFFFFFF); }
    private static int rotateColor(int color,double factor) {
        int r=(int)Math.min(255,((color>>16)&255)*(1+factor));
        int g=(int)Math.min(255,((color>>8)&255)*(1+factor));
        int b=(int)Math.min(255,(color&255)*(1+factor));
        return (r<<16)|(g<<8)|b;
    }
}
