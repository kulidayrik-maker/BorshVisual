package ua.borsh;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * 3D-аксессуары из каталога Pulse: питомец, крылья, головной убор, рюкзак и плащ — все одновременно.
 * Лаунчер пишет выбор в config/borshvisual-model-cosmetics.json ({"pet":id,"wings":id,...}).
 * Сами модели лежат внутри мода (catalog.json.gz), поэтому по сети ходят только номера:
 * друзья с Borsh Visual видят твои аксессуары, а ты — их.
 */
public final class ModelCosmetics {
    public static final List<String> SLOTS = List.of("pet", "wings", "hat", "bodywear", "cape");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-model-cosmetics.json");
    private static final Path LEGACY = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-model-cosmetic.json");

    private static volatile Map<Integer, JsonObject> catalog;
    private static boolean catalogStarted;
    private static volatile Map<String, Integer> local = Map.of();
    private static Path lastFile;
    private static long lastModified = Long.MIN_VALUE, lastSize = -1, lastPoll;
    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static final Set<Integer> FAILED = new HashSet<>();
    private static final Map<Integer, Identifier> CAPES = new HashMap<>();
    private static final Map<UUID, double[]> PETS = new HashMap<>();
    private static String lastError = "";

    private static final class Keyframe {
        final float time;
        final float[] rotation;
        Keyframe(float time, float[] rotation) { this.time = time; this.rotation = rotation; }
    }
    private static final class AnimationTrack {
        final float length;
        final boolean loop;
        final Map<String, List<Keyframe>> bones;
        AnimationTrack(float length, boolean loop, Map<String, List<Keyframe>> bones) {
            this.length = Math.max(.001f, length); this.loop = loop; this.bones = bones;
        }
    }
    private static final class Entry {
        String type;
        JsonObject modelJson, geometry;
        Identifier texture;
        Map<String, AnimationTrack> animations;
        Map<String, JsonObject> byName = new HashMap<>();
        List<JsonObject> roots = new ArrayList<>();
        float tw, th;
        int position;
    }
    private ModelCosmetics() {}

    // ---------- каталог и выбор ----------

    private static synchronized void ensureCatalog() {
        if (catalogStarted) return;
        catalogStarted = true;
        Thread t = new Thread(() -> {
            Map<Integer, JsonObject> map = new HashMap<>();
            try (var in = ModelCosmetics.class.getResourceAsStream("/assets/borshvisual/cosmetics/catalog.json.gz")) {
                if (in != null) {
                    JsonArray all = JsonParser.parseReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)).getAsJsonArray();
                    for (JsonElement e : all) { JsonObject o = e.getAsJsonObject(); map.put(o.get("id").getAsInt(), o); }
                }
            } catch (Exception ex) {
                System.err.println("[BorshVisual] Не удалось загрузить каталог аксессуаров: " + ex);
            }
            catalog = map;
        }, "borsh-cosmetic-catalog");
        t.setDaemon(true);
        t.start();
    }

    public static void tick(MinecraftClient mc) {
        if (mc == null) return;
        ensureCatalog();
        if (++lastPoll % 20 != 0) return;
        try {
            Path f = Files.exists(FILE) ? FILE : Files.exists(LEGACY) ? LEGACY : null;
            if (f == null) { local = Map.of(); lastFile = null; lastModified = Long.MIN_VALUE; return; }
            long modified = Files.getLastModifiedTime(f).toMillis(), size = Files.size(f);
            if (f.equals(lastFile) && modified == lastModified && size == lastSize) return;
            JsonObject root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Integer> next = new LinkedHashMap<>();
            if (f.equals(FILE)) {
                for (String slot : SLOTS) if (root.has(slot) && root.get(slot).getAsInt() > 0) next.put(slot, root.get(slot).getAsInt());
            } else if (root.has("id") && root.has("type") && SLOTS.contains(root.get("type").getAsString())) {
                next.put(root.get("type").getAsString(), root.get("id").getAsInt());   // старый формат: один предмет
            }
            local = Map.copyOf(next);
            lastFile = f; lastModified = modified; lastSize = size; lastError = "";
        } catch (Exception e) {
            String message = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (!message.equals(lastError)) { System.err.println("[BorshVisual] Выбор аксессуаров не прочитан: " + message); lastError = message; }
        }
    }

    /** Мой выбор для отправки друзьям: {"pet":12,"cape":75}. */
    public static JsonObject slotsJson() {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, Integer> e : local.entrySet()) o.addProperty(e.getKey(), e.getValue());
        return o;
    }

    /** Разбор чужого выбора из presence: только известные слоты и разумные номера. */
    public static Map<String, Integer> parseSlots(JsonElement el) {
        if (el == null || !el.isJsonObject()) return Map.of();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String slot : SLOTS) {
            try {
                JsonElement v = el.getAsJsonObject().get(slot);
                if (v != null && v.isJsonPrimitive()) { int id = v.getAsInt(); if (id > 0 && id < 100000) out.put(slot, id); }
            } catch (RuntimeException ignored) { }
        }
        return Map.copyOf(out);
    }

    // ---------- плащи ----------

    private static NativeImageBackedTexture decode(String base64) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(base64);
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) { return new NativeImageBackedTexture(NativeImage.read(in)); }
    }

    /** Текстура плаща игрока или null. Зовётся из CapeMixin при получении скина. */
    public static Identifier capeFor(AbstractClientPlayerEntity p) {
        var mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return null;
        Map<String, Integer> slots = p == mc.player ? local : Emotes.remoteModels(p);
        Integer id = slots == null ? null : slots.get("cape");
        if (id == null) return null;
        Identifier known = CAPES.get(id);
        if (known != null) return known;
        Map<Integer, JsonObject> cat = catalog;
        if (cat == null || FAILED.contains(-id) || !mc.isOnThread()) return null;
        try {
            JsonObject item = cat.get(id);
            if (item == null || !item.has("texture")) { FAILED.add(-id); return null; }
            Identifier tex = Identifier.of("borshvisual", "cosmetics/cape" + id);
            mc.getTextureManager().registerTexture(tex, decode(item.get("texture").getAsString()));
            CAPES.put(id, tex);
            return tex;
        } catch (Exception e) {
            FAILED.add(-id);
            System.err.println("[BorshVisual] Плащ " + id + " не загружен: " + e);
            return null;
        }
    }

    // ---------- модели ----------

    private static Entry entry(MinecraftClient mc, int id) {
        Entry e = ENTRIES.get(id);
        if (e != null) return e;
        Map<Integer, JsonObject> cat = catalog;
        if (cat == null || FAILED.contains(id)) return null;
        try {
            JsonObject item = cat.get(id);
            if (item == null || !item.has("model_json")) { FAILED.add(id); return null; }
            JsonObject mj = item.getAsJsonObject("model_json");
            JsonArray geometries = mj.getAsJsonObject("model").getAsJsonArray("minecraft:geometry");
            if (geometries == null || geometries.isEmpty()) { FAILED.add(id); return null; }
            e = new Entry();
            e.type = getString(item, "type", "");
            e.modelJson = mj;
            e.geometry = geometries.get(0).getAsJsonObject();
            JsonObject description = e.geometry.has("description") ? e.geometry.getAsJsonObject("description") : new JsonObject();
            e.tw = getFloat(description, "texture_width", 64);
            e.th = getFloat(description, "texture_height", 64);
            e.position = getInt(mj, "pos", 1);
            e.animations = parseAnimations(mj);
            JsonArray bones = e.geometry.has("bones") ? e.geometry.getAsJsonArray("bones") : new JsonArray();
            for (JsonElement b : bones) if (b.isJsonObject()) e.byName.put(getString(b.getAsJsonObject(), "name", ""), b.getAsJsonObject());
            for (JsonElement b : bones) {
                if (!b.isJsonObject()) continue;
                JsonObject bone = b.getAsJsonObject();
                if (!bone.has("parent") || !e.byName.containsKey(bone.get("parent").getAsString())) e.roots.add(bone);
            }
            e.texture = Identifier.of("borshvisual", "cosmetics/m" + id);
            mc.getTextureManager().registerTexture(e.texture, decode(mj.get("texture").getAsString()));
            ENTRIES.put(id, e);
            return e;
        } catch (Exception ex) {
            FAILED.add(id);
            System.err.println("[BorshVisual] Аксессуар " + id + " не загружен: " + ex);
            return null;
        }
    }

    /** Рисует аксессуары меня (от третьего лица) и друзей с Borsh Visual. Вызывается из WorldVisuals. */
    public static void renderAll(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers, boolean thirdPerson) {
        if (mc.world == null || mc.player == null || catalog == null) return;
        float td = mc.getRenderTickCounter().getTickDelta(true);
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            boolean me = p == mc.player;
            if (!p.isAlive() || p.isSpectator() || p.isInvisible() || me && !thirdPerson) continue;
            if (!me && mc.player.squaredDistanceTo(p) > 4096) continue;
            Map<String, Integer> slots = me ? local : Emotes.remoteModels(p);
            if (slots == null || slots.isEmpty()) continue;
            for (Map.Entry<String, Integer> s : slots.entrySet()) {
                if ("cape".equals(s.getKey())) continue;
                Entry en = entry(mc, s.getValue());
                if (en != null) draw(mc, matrices, consumers, p, en, td);
            }
        }
        if (PETS.size() > 64) PETS.clear();
    }

    private static float wrapDeg(double d) {
        while (d > 180) d -= 360;
        while (d < -180) d += 360;
        return (float) d;
    }

    private static void draw(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers,
                             AbstractClientPlayerEntity player, Entry en, float td) {
        try {
            JsonObject mj = en.modelJson;
            boolean pet = "pet".equals(en.type);
            float x = getFloat(mj, "x", 0), y = getFloat(mj, "y", 0), z = getFloat(mj, "z", 0);
            float scale = clamp(getFloat(mj, "scale", 1), 0.1f, 3.0f);
            float yaw = getFloat(mj, "yaw", 0), pitch = getFloat(mj, "pitch", 0), roll = getFloat(mj, "roll", 0);
            float age = player.age + td;
            double px = player.prevX + (player.getX() - player.prevX) * td;
            double py = player.prevY + (player.getY() - player.prevY) * td;
            double pz = player.prevZ + (player.getZ() - player.prevZ) * td;
            float bodyYaw = MathHelper.lerpAngleDegrees(td, player.prevBodyYaw, player.bodyYaw);
            float headYaw = MathHelper.lerpAngleDegrees(td, player.prevHeadYaw, player.headYaw);
            float headPitch = player.prevPitch + (player.getPitch() - player.prevPitch) * td;
            AnimationTrack animation = chooseAnimation(player, en.animations);

            matrices.push();
            if (pet) {
                // питомец плавно летит за хозяином, а не приклеен к нему
                double[] st = PETS.computeIfAbsent(player.getUuid(), k -> new double[]{Double.NaN, 0, 0, 0, 0});
                double r = Math.toRadians(bodyYaw);
                double tx = px - Math.cos(r) * 0.85 + Math.sin(r) * 0.35;
                double ty = py + 0.85 + Math.sin(age * 0.09) * 0.06;
                double tz = pz - Math.sin(r) * 0.85 - Math.cos(r) * 0.35;
                long now = System.nanoTime();
                if (Double.isNaN(st[0]) || Math.hypot(tx - st[0], tz - st[2]) > 8) { st[0] = tx; st[1] = ty; st[2] = tz; st[3] = bodyYaw; st[4] = now; }
                double f = 1 - Math.exp(-Math.min(0.1, (now - st[4]) / 1e9) * 6);
                st[4] = now;
                st[0] += (tx - st[0]) * f; st[1] += (ty - st[1]) * f; st[2] += (tz - st[2]) * f;
                st[3] += wrapDeg(bodyYaw - st[3]) * f;
                matrices.translate(st[0], st[1], st[2]);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) (180.0 - st[3])));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) Math.sin(age * 0.035) * 18));
                scale *= 0.72f;
            } else {
                matrices.translate(px, py - (player.isSneaking() ? 0.18 : 0), pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - bodyYaw));
                if (en.position == 2) {
                    matrices.translate(0, 1.5, 0);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(headYaw - bodyYaw));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(headPitch));
                } else {
                    matrices.translate(0, 1.2, 0);
                }
            }
            matrices.translate(x, y, z);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-pitch));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
            matrices.scale(scale, scale, scale);

            VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(en.texture));
            for (JsonObject bone : en.roots) renderBone(out, matrices, bone, en.byName, en.tw, en.th, animation, age / 20.0f, 0);
            matrices.pop();
        } catch (Exception e) {
            if (!e.getClass().getSimpleName().equals(lastError)) {
                lastError = e.getClass().getSimpleName();
                System.err.println("[BorshVisual] 3D-аксессуар пропущен: " + e);
            }
        }
    }

    private static void renderBone(VertexConsumer out, MatrixStack matrices, JsonObject bone,
                                   Map<String, JsonObject> byName, float tw, float th,
                                   AnimationTrack animation, float animationTime, int depth) {
        if (depth > 20 || getBoolean(bone, "neverRender", false)) return;
        matrices.push();
        float[] pivot = array3(bone, "pivot");
        matrices.translate(-pivot[0] / 16.0, pivot[1] / 16.0, pivot[2] / 16.0);
        float[] rotation = array3(bone, "rotation");
        float[] animated = animationRotation(animation, getString(bone, "name", ""), animationTime);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-(rotation[0] + animated[0])));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-(rotation[1] + animated[1])));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation[2] + animated[2]));
        matrices.translate(pivot[0] / 16.0, -pivot[1] / 16.0, -pivot[2] / 16.0);
        if (bone.has("cubes") && bone.get("cubes").isJsonArray()) {
            for (JsonElement cube : bone.getAsJsonArray("cubes")) {
                if (cube.isJsonObject()) renderCube(out, matrices, cube.getAsJsonObject(), bone, tw, th);
            }
        }
        String name = getString(bone, "name", "");
        for (JsonObject child : byName.values()) {
            if (child.has("parent") && name.equals(child.get("parent").getAsString()))
                renderBone(out, matrices, child, byName, tw, th, animation, animationTime, depth + 1);
        }
        matrices.pop();
    }

    private static void renderCube(VertexConsumer out, MatrixStack matrices, JsonObject cube,
                                   JsonObject bone, float tw, float th) {
        float[] origin = array3(cube, "origin");
        float[] size = array3(cube, "size");
        float[] pivot = array3(cube, "pivot");
        float[] rotation = array3(cube, "rotation");
        float inflate = getFloat(cube, "inflate", getFloat(bone, "inflate", 0)) / 16.0f;
        float x0 = -(origin[0] + size[0]) / 16.0f - inflate;
        float x1 = -origin[0] / 16.0f + inflate;
        float y0 = origin[1] / 16.0f - inflate;
        float y1 = (origin[1] + size[1]) / 16.0f + inflate;
        float z0 = origin[2] / 16.0f - inflate;
        float z1 = (origin[2] + size[2]) / 16.0f + inflate;
        float[][] v = {
            {x0,y0,z0},{x0,y0,z1},{x0,y1,z0},{x0,y1,z1},
            {x1,y1,z0},{x1,y1,z1},{x1,y0,z0},{x1,y0,z1}
        };
        // The catalogue geometry is not mirrored by default. Keep the Bedrock face winding
        // used by Pulse's GeoModelParser (west/east are opposite the mirrored variant).
        int[][] faceVertices = {{3,2,0,1},{4,5,7,6},{2,4,6,0},{5,3,1,7},{3,5,4,2},{0,6,7,1}};
        String[] faceNames = {"west","east","north","south","up","down"};
        matrices.push();
        matrices.translate(-pivot[0] / 16.0, pivot[1] / 16.0, pivot[2] / 16.0);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-rotation[0]));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-rotation[1]));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation[2]));
        matrices.translate(pivot[0] / 16.0, -pivot[1] / 16.0, -pivot[2] / 16.0);
        MatrixStack.Entry entry = matrices.peek();
        for (int face = 0; face < faceNames.length; face++) {
            float[][] uvs = faceUvs(cube, faceNames[face], size, tw, th);
            if (uvs == null) continue;
            int[] ids = faceVertices[face];
            float[] normal = faceNormal(face);
            vertex(out, entry, v[ids[0]], uvs[0], normal);
            vertex(out, entry, v[ids[1]], uvs[1], normal);
            vertex(out, entry, v[ids[2]], uvs[2], normal);
            vertex(out, entry, v[ids[0]], uvs[0], normal);
            vertex(out, entry, v[ids[2]], uvs[2], normal);
            vertex(out, entry, v[ids[3]], uvs[3], normal);
        }
        matrices.pop();
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry entry, float[] p, float[] uv, float[] normal) {
        out.vertex(entry, p[0], p[1], p[2]).color(255, 255, 255, 255)
            .texture(uv[0], uv[1]).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(entry, normal[0], normal[1], normal[2]);
    }

    private static float[][] faceUvs(JsonObject cube, String face, float[] size, float tw, float th) {
        if (!cube.has("uv")) return null;
        JsonElement uvElement = cube.get("uv");
        float u, v, w, h;
        int rotation = 0;
        if (uvElement.isJsonObject()) {
            JsonObject faces = uvElement.getAsJsonObject();
            if (!faces.has(face) || !faces.get(face).isJsonObject()) return null;
            JsonObject data = faces.getAsJsonObject(face);
            float[] uv = array2(data, "uv", new float[]{0,0});
            float[] uvSize = array2(data, "uv_size", new float[]{1,1});
            u=uv[0];v=uv[1];w=uvSize[0];h=uvSize[1];rotation=getInt(data,"uv_rotation",0);
        } else if (uvElement.isJsonArray()) {
            float[] uv = array2(cube,"uv",new float[]{0,0});
            float d=size[2],sx=size[0],sy=size[1];
            switch(face){
                case "west" -> {u=uv[0]+d+sx;v=uv[1]+d;w=d;h=sy;}
                case "east" -> {u=uv[0];v=uv[1]+d;w=d;h=sy;}
                case "north" -> {u=uv[0]+d;v=uv[1]+d;w=sx;h=sy;}
                case "south" -> {u=uv[0]+d+sx+d;v=uv[1]+d;w=sx;h=sy;}
                case "up" -> {u=uv[0]+d;v=uv[1];w=sx;h=d;}
                default -> {u=uv[0]+d+sx;v=uv[1]+d;w=sx;h=-d;}
            }
        } else return null;
        float[][] result = new float[4][2];
        if (Math.abs(w) < 0.001f || Math.abs(h) < 0.001f) return null;
        int turns = Math.floorMod(rotation,360)/90;
        float[][] px={{u,v},{u+w,v},{u+w,v+h},{u,v+h}};
        for(int i=0;i<4;i++){
            int at=Math.floorMod(i+turns,4);
            result[i][0]=px[at][0]/tw;
            result[i][1]=px[at][1]/th;
        }
        return result;
    }

    private static Map<String, AnimationTrack> parseAnimations(JsonObject modelJson) {
        if (modelJson == null || !modelJson.has("animation") || !modelJson.get("animation").isJsonObject()) return Map.of();
        JsonObject animationRoot = modelJson.getAsJsonObject("animation");
        if (!animationRoot.has("animations") || !animationRoot.get("animations").isJsonObject()) return Map.of();
        Map<String, AnimationTrack> result = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : animationRoot.getAsJsonObject("animations").entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject animation = entry.getValue().getAsJsonObject();
            Map<String, List<Keyframe>> tracks = new HashMap<>();
            if (animation.has("bones") && animation.get("bones").isJsonObject()) {
                for (Map.Entry<String, JsonElement> boneEntry : animation.getAsJsonObject("bones").entrySet()) {
                    if (!boneEntry.getValue().isJsonObject()) continue;
                    JsonObject boneAnimation = boneEntry.getValue().getAsJsonObject();
                    if (!boneAnimation.has("rotation") || !boneAnimation.get("rotation").isJsonObject()) continue;
                    List<Keyframe> frames = new ArrayList<>();
                    for (Map.Entry<String, JsonElement> frameEntry : boneAnimation.getAsJsonObject("rotation").entrySet()) {
                        try {
                            float time = Float.parseFloat(frameEntry.getKey());
                            float[] value = rotationValue(frameEntry.getValue());
                            if (value != null) frames.add(new Keyframe(time, value));
                        } catch (NumberFormatException ignored) {}
                    }
                    if (!frames.isEmpty()) {
                        frames.sort(Comparator.comparingDouble(frame -> frame.time));
                        tracks.put(boneEntry.getKey().toLowerCase(Locale.ROOT), frames);
                    }
                }
            }
            float length = getFloat(animation, "animation_length", 1.0f);
            boolean loop = getBoolean(animation, "loop", true);
            if (!tracks.isEmpty()) result.put(entry.getKey().toLowerCase(Locale.ROOT), new AnimationTrack(length, loop, tracks));
        }
        return result;
    }

    private static float[] rotationValue(JsonElement element) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonArray()) {
            JsonArray a = element.getAsJsonArray();
            if (a.size() < 3) return null;
            return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
        }
        if (element.isJsonObject()) {
            JsonObject o = element.getAsJsonObject();
            if (o.has("post")) return rotationValue(o.get("post"));
            if (o.has("vector")) return rotationValue(o.get("vector"));
            if (o.has("pre")) return rotationValue(o.get("pre"));
        }
        return null;
    }

    private static AnimationTrack chooseAnimation(PlayerEntity player, Map<String, AnimationTrack> animations) {
        if (animations.isEmpty()) return null;
        String[] preferred;
        if (player.isGliding()) preferred = new String[]{"elytra", "flying", "fly"};
        else if (player.isSwimming()) preferred = new String[]{"swimming", "swimmings", "idle.water"};
        else if (player.isSneaking()) preferred = new String[]{"sneak", "idle.sneak"};
        else {
            double dx = player.getX() - player.prevX, dz = player.getZ() - player.prevZ;
            if (dx * dx + dz * dz > 0.0016) preferred = new String[]{"moving", "walking", "walk", "run"};
            else preferred = new String[]{"idle", "main", "anim"};
        }
        for (String candidate : preferred) {
            AnimationTrack track = animations.get(candidate.toLowerCase(Locale.ROOT));
            if (track != null) return track;
        }
        return animations.values().iterator().next();
    }

    private static float[] animationRotation(AnimationTrack animation, String boneName, float time) {
        if (animation == null || boneName == null) return new float[]{0,0,0};
        List<Keyframe> frames = animation.bones.get(boneName.toLowerCase(Locale.ROOT));
        if (frames == null || frames.isEmpty()) return new float[]{0,0,0};
        if (frames.size() == 1) return frames.get(0).rotation;
        float t = animation.loop ? time % animation.length : Math.min(time, animation.length);
        if (t < 0) t += animation.length;
        Keyframe left = frames.get(0), right = frames.get(frames.size() - 1);
        float sample = t;
        if (t < frames.get(0).time) {
            if (animation.loop) {
                left = frames.get(frames.size() - 1);
                right = frames.get(0);
                sample = t + animation.length;
            } else return frames.get(0).rotation;
        } else if (t > frames.get(frames.size() - 1).time) {
            if (animation.loop) {
                left = frames.get(frames.size() - 1);
                right = frames.get(0);
                sample = t;
            } else return frames.get(frames.size() - 1).rotation;
        } else {
            for (int i = 0; i < frames.size() - 1; i++) {
                if (t >= frames.get(i).time && t <= frames.get(i + 1).time) {
                    left = frames.get(i); right = frames.get(i + 1); break;
                }
            }
        }
        float rightTime = right.time;
        if (rightTime <= left.time) rightTime += animation.length;
        float alpha = Math.max(0, Math.min(1, (sample - left.time) / Math.max(0.0001f, rightTime - left.time)));
        return new float[]{
            left.rotation[0] + (right.rotation[0] - left.rotation[0]) * alpha,
            left.rotation[1] + (right.rotation[1] - left.rotation[1]) * alpha,
            left.rotation[2] + (right.rotation[2] - left.rotation[2]) * alpha
        };
    }

    private static float[] faceNormal(int face) {
        return switch(face){case 0 -> new float[]{-1,0,0};case 1 -> new float[]{1,0,0};case 2 -> new float[]{0,0,-1};case 3 -> new float[]{0,0,1};case 4 -> new float[]{0,1,0};default -> new float[]{0,-1,0};};
    }
    private static float[] array3(JsonObject o,String key){
        if(!o.has(key)||!o.get(key).isJsonArray())return new float[]{0,0,0};JsonArray a=o.getAsJsonArray(key);return new float[]{a.size()>0?a.get(0).getAsFloat():0,a.size()>1?a.get(1).getAsFloat():0,a.size()>2?a.get(2).getAsFloat():0};
    }
    private static float[] array2(JsonObject o,String key,float[] fallback){
        if(!o.has(key)||!o.get(key).isJsonArray())return fallback;JsonArray a=o.getAsJsonArray(key);return new float[]{a.size()>0?a.get(0).getAsFloat():fallback[0],a.size()>1?a.get(1).getAsFloat():fallback[1]};
    }
    private static int getInt(JsonObject o,String key,int fallback){try{return o.has(key)?o.get(key).getAsInt():fallback;}catch(Exception e){return fallback;}}
    private static float getFloat(JsonObject o,String key,float fallback){try{return o.has(key)?o.get(key).getAsFloat():fallback;}catch(Exception e){return fallback;}}
    private static String getString(JsonObject o,String key,String fallback){try{return o.has(key)?o.get(key).getAsString():fallback;}catch(Exception e){return fallback;}}
    private static boolean getBoolean(JsonObject o,String key,boolean fallback){try{return o.has(key)?o.get(key).getAsBoolean():fallback;}catch(Exception e){return fallback;}}
    private static float clamp(float value,float min,float max){return Math.max(min,Math.min(max,value));}
}
