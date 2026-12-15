package ua.borsh;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Renders the selected Bedrock-geometry cosmetic locally in third person.
 * The launcher writes the selected model and its texture to config/borshvisual-model-cosmetic.json.
 * This implementation is intentionally local-only; sharing models with other players needs a server relay.
 */
public final class ModelCosmetics {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("borshvisual-model-cosmetic.json");
    private static final Identifier TEXTURE_ID = Identifier.of("borshvisual", "cosmetics/selected");
    private static final String[] FACES = {"west", "east", "north", "south", "up", "down"};
    private static long lastModified = Long.MIN_VALUE;
    private static long lastSize = -1;
    private static long lastPoll;
    private static JsonObject selected;
    private static NativeImageBackedTexture texture;
    private static Map<String, AnimationTrack> animations = Map.of();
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
    private ModelCosmetics() {}

    /** True when a launcher-selected 3D item is present; used to prevent cosmetic stacking. */
    public static boolean isEquipped() { return selected != null || Files.exists(FILE); }

    public static void tick(MinecraftClient mc) {
        if (mc == null) return;
        if (++lastPoll % 20 != 0) return;
        reloadIfChanged(mc);
    }

    private static void reloadIfChanged(MinecraftClient mc) {
        try {
            if (!Files.exists(FILE)) {
                if (selected != null || texture != null) clear(mc);
                lastModified = Long.MIN_VALUE;
                lastSize = -1;
                return;
            }
            long modified = Files.getLastModifiedTime(FILE).toMillis();
            long size = Files.size(FILE);
            if (modified == lastModified && size == lastSize) return;
            String raw = Files.readString(FILE, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            JsonObject modelJson = root.has("model_json") && root.get("model_json").isJsonObject()
                ? root.getAsJsonObject("model_json") : null;
            if (modelJson == null || !modelJson.has("model") || !modelJson.has("texture")) {
                clear(mc);
                lastModified = modified;
                lastSize = size;
                return;
            }
            byte[] imageBytes = Base64.getDecoder().decode(modelJson.get("texture").getAsString());
            NativeImage image;
            try (ByteArrayInputStream in = new ByteArrayInputStream(imageBytes)) {
                image = NativeImage.read(in);
            }
            if (texture != null) {
                mc.getTextureManager().destroyTexture(TEXTURE_ID);
                texture = null;
            }
            NativeImageBackedTexture next = new NativeImageBackedTexture(image);
            mc.getTextureManager().registerTexture(TEXTURE_ID, next);
            texture = next;
            selected = root;
            animations = parseAnimations(modelJson);
            lastModified = modified;
            lastSize = size;
            lastError = "";
        } catch (Exception e) {
            String message = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (!message.equals(lastError)) {
                System.err.println("[BorshVisual] Failed to load selected 3D cosmetic: " + message);
                lastError = message;
            }
        }
    }

    private static void clear(MinecraftClient mc) {
        selected = null;
        animations = Map.of();
        try { mc.getTextureManager().destroyTexture(TEXTURE_ID); } catch (Exception ignored) {}
        texture = null;
    }

    public static void render(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers,
                              net.minecraft.client.network.ClientPlayerEntity player, boolean thirdPerson) {
        if (!thirdPerson || selected == null || texture == null || player == null || !player.isAlive()) return;
        boolean matricesPushed = false;
        try {
            JsonObject modelJson = selected.getAsJsonObject("model_json");
            JsonObject model = modelJson.getAsJsonObject("model");
            JsonArray geometries = model.getAsJsonArray("minecraft:geometry");
            if (geometries == null || geometries.isEmpty()) return;
            JsonObject geometry = geometries.get(0).getAsJsonObject();
            JsonObject description = geometry.has("description") ? geometry.getAsJsonObject("description") : new JsonObject();
            float textureWidth = getFloat(description, "texture_width", 64);
            float textureHeight = getFloat(description, "texture_height", 64);
            int position = getInt(modelJson, "pos", 1);
            boolean headMounted = position == 2 || "hat".equals(getString(selected, "type", ""));
            AnimationTrack animation = chooseAnimation(player);
            float animationTime = (player.age + mc.getRenderTickCounter().getTickDelta(true)) / 20.0f;
            float x = getFloat(modelJson, "x", 0);
            // Pulse pet models use a wide side offset for its own large preview canvas.
            // Borsh keeps the companion nearer to the player's shoulder in the smaller view.
            if ("pet".equals(getString(selected, "type", ""))) x *= 0.68f;
            float y = getFloat(modelJson, "y", 0);
            float z = getFloat(modelJson, "z", 0);
            float scale = clamp(getFloat(modelJson, "scale", 1), 0.1f, 3.0f);
            scale = fitModelScale(geometry, getString(selected, "type", ""), scale);
            float yaw = getFloat(modelJson, "yaw", 0);
            float pitch = getFloat(modelJson, "pitch", 0);
            float roll = getFloat(modelJson, "roll", 0);
            float age = player.age + mc.getRenderTickCounter().getTickDelta(true);

            matrices.push();
            matricesPushed = true;
            matrices.translate(player.getX(), player.getY(), player.getZ());
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - player.getBodyYaw()));
            // Vanilla player model root is 1.5 blocks above the entity origin.
            // This renderer runs from WorldRender (outside LivingEntityRenderer's
            // model-space X/Y flip). Pulse's inner Z180 is cancelled by that outer
            // flip, so in world space we use the final frame directly: no extra Z180.
            matrices.translate(0, headMounted ? 1.5 : 0.75, 0);
            if (headMounted) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(player.getHeadYaw() - player.getBodyYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(player.getPitch()));
            }
            matrices.translate(x, y + (headMounted ? 0f : -0.3f), z);
            // Pulse root order: Y yaw -> X pitch -> Z roll. Preserve pitch sign.
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
            matrices.scale(scale, scale, scale);

            VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE_ID));
            JsonArray bones = geometry.has("bones") ? geometry.getAsJsonArray("bones") : new JsonArray();
            Map<String, JsonObject> byName = new HashMap<>();
            for (JsonElement element : bones) {
                if (!element.isJsonObject()) continue;
                JsonObject bone = element.getAsJsonObject();
                byName.put(getString(bone, "name", ""), bone);
            }
            for (JsonElement element : bones) {
                if (!element.isJsonObject()) continue;
                JsonObject bone = element.getAsJsonObject();
                if (!bone.has("parent") || !byName.containsKey(bone.get("parent").getAsString())) {
                    renderBone(out, matrices, bone, byName, textureWidth, textureHeight, animation, animationTime, 0);
                }
            }
            matrices.pop();
            matricesPushed = false;
        } catch (Exception e) {
            if (matricesPushed) {
                try { matrices.pop(); } catch (Exception ignored) {}
            }
            // Avoid log spam from cosmetic data; the model is optional and should never crash rendering.
            if (!e.getClass().getSimpleName().equals(lastError)) {
                lastError = e.getClass().getSimpleName();
                System.err.println("[BorshVisual] 3D cosmetic render skipped: " + e);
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
        // Pulse's Gecko helper applies rotations in Z → Y → X order.
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation[2] + animated[2]));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-(rotation[1] + animated[1])));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-(rotation[0] + animated[0])));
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
        // Match Pulse GeoModelParser: flat cubes still need a tiny measurable depth.
        float[] thickX = thicken(x0, x1), thickY = thicken(y0, y1), thickZ = thicken(z0, z1);
        x0 = thickX[0]; x1 = thickX[1]; y0 = thickY[0]; y1 = thickY[1]; z0 = thickZ[0]; z1 = thickZ[1];
        float[][] v = {
            {x0,y0,z0},{x0,y0,z1},{x0,y1,z0},{x0,y1,z1},
            {x1,y1,z0},{x1,y1,z1},{x1,y0,z0},{x1,y0,z1}
        };
        // The catalogue geometry is not mirrored by default. Keep the Bedrock face winding
        // used by Pulse's GeoModelParser (west/east are opposite the mirrored variant).
        boolean mirror = getBoolean(cube, "mirror", false);
        boolean legacyUv = cube.has("uv") && cube.get("uv").isJsonArray();
        int[][] faceVertices = mirror
            ? (legacyUv
                ? new int[][]{{4,5,7,6},{3,2,0,1},{2,4,6,0},{5,3,1,7},{3,5,4,2},{0,6,7,1}}
                : new int[][]{{4,5,7,6},{3,2,0,1},{2,4,6,0},{5,3,1,7},{0,6,7,1},{3,5,4,2}})
            : new int[][]{{3,2,0,1},{4,5,7,6},{2,4,6,0},{5,3,1,7},{3,5,4,2},{0,6,7,1}};
        String[] faceNames = {"west","east","north","south","up","down"};
        matrices.push();
        matrices.translate(-pivot[0] / 16.0, pivot[1] / 16.0, pivot[2] / 16.0);
        // Match Pulse's cube rotation order: Z → Y → X.
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation[2]));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-rotation[1]));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-rotation[0]));
        matrices.translate(pivot[0] / 16.0, -pivot[1] / 16.0, -pivot[2] / 16.0);
        MatrixStack.Entry entry = matrices.peek();
        for (int face = 0; face < faceNames.length; face++) {
            float[][] uvs = faceUvs(cube, faceNames[face], size, tw, th, mirror);
            if (uvs == null) continue;
            int[] ids = faceVertices[face];
            float[] normal = faceNormal(face);
            if (mirror && face < 2) normal[0] = -normal[0];
            vertex(out, entry, v[ids[0]], uvs[0], normal);
            vertex(out, entry, v[ids[1]], uvs[1], normal);
            vertex(out, entry, v[ids[2]], uvs[2], normal);
            vertex(out, entry, v[ids[0]], uvs[0], normal);
            vertex(out, entry, v[ids[2]], uvs[2], normal);
            vertex(out, entry, v[ids[3]], uvs[3], normal);
        }
        matrices.pop();
    }

    private static float[] thicken(float min, float max) {
        if (max - min < 0.0005f) {
            float mid = (min + max) * 0.5f;
            return new float[]{mid - 0.001f, mid + 0.001f};
        }
        return new float[]{min, max};
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry entry, float[] p, float[] uv, float[] normal) {
        out.vertex(entry, p[0], p[1], p[2]).color(255, 255, 255, 255)
            .texture(uv[0], uv[1]).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(entry, normal[0], normal[1], normal[2]);
    }

    private static float[][] faceUvs(JsonObject cube, String face, float[] size, float tw, float th, boolean mirror) {
        if (!cube.has("uv")) return null;
        JsonElement uvElement = cube.get("uv");
        float u, v, w, h;
        int rotation = 0;
        if (uvElement.isJsonObject()) {
            JsonObject faces = uvElement.getAsJsonObject();
            if (!faces.has(face) || !faces.get(face).isJsonObject()) return null;
            JsonObject data = faces.getAsJsonObject(face);
            if (!data.has("uv") || !data.has("uv_size")) return null;
            float[] uv = array2(data, "uv", new float[]{0,0});
            float[] uvSize = array2(data, "uv_size", new float[]{0,0});
            u=uv[0];v=uv[1];w=uvSize[0];h=uvSize[1];rotation=getInt(data,"uv_rotation",0);
        } else if (uvElement.isJsonArray()) {
            float[] uv = array2(cube,"uv",new float[]{0,0});
            float dx=(float)Math.floor(size[0]),dy=(float)Math.floor(size[1]),dz=(float)Math.floor(size[2]);
            switch(face){
                case "west" -> {u=uv[0]+dz+dx;v=uv[1]+dz;w=dz;h=dy;}
                case "east" -> {u=uv[0];v=uv[1]+dz;w=dz;h=dy;}
                case "north" -> {u=uv[0]+dz;v=uv[1]+dz;w=dx;h=dy;}
                case "south" -> {u=uv[0]+dz+dx+dz;v=uv[1]+dz;w=dx;h=dy;}
                case "up" -> {u=uv[0]+dz;v=uv[1];w=dx;h=dz;}
                default -> {u=uv[0]+dz+dx;v=uv[1]+dz;w=dx;h=-dz;}
            }
        } else return null;
        if (Math.abs(w)<0.001f || Math.abs(h)<0.001f) return null;
        float u0=u/tw,u1=(u+w)/tw;
        // Same U flip as Pulse GeoModelParser for non-mirrored cubes.
        if (!mirror) { float swap=u0;u0=u1;u1=swap; }
        float v0=v/th,v1=(v+h)/th;
        float[][] corners={{u0,v0},{u1,v0},{u1,v1},{u0,v1}};
        float[][] result=new float[4][2];
        int turns=Math.floorMod(rotation,360)/90;
        for(int i=0;i<4;i++) result[i]=corners[(i+turns)%4].clone();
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

    private static AnimationTrack chooseAnimation(net.minecraft.client.network.ClientPlayerEntity player) {
        if (animations.isEmpty()) return null;
        String[] preferred;
        if (player.isGliding()) preferred = new String[]{"elytra", "flying", "fly"};
        else if (player.isSwimming()) preferred = new String[]{"swimming", "swimmings", "idle.water"};
        else if (player.isSneaking()) preferred = new String[]{"sneak", "idle.sneak"};
        else {
            var velocity = player.getVelocity();
            if (velocity.x * velocity.x + velocity.z * velocity.z > 0.003) preferred = new String[]{"moving", "walking", "walk", "run"};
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
    /** Bounds oversized imported models around a sane player-sized envelope. */
    private static float fitModelScale(JsonObject geometry, String type, float authoredScale) {
        float minX=Float.POSITIVE_INFINITY, minY=Float.POSITIVE_INFINITY, minZ=Float.POSITIVE_INFINITY;
        float maxX=Float.NEGATIVE_INFINITY, maxY=Float.NEGATIVE_INFINITY, maxZ=Float.NEGATIVE_INFINITY;
        JsonArray bones = geometry.has("bones") && geometry.get("bones").isJsonArray()
            ? geometry.getAsJsonArray("bones") : new JsonArray();
        for (JsonElement element : bones) {
            if (!element.isJsonObject()) continue;
            JsonObject bone = element.getAsJsonObject();
            // Include pivots in the conservative envelope; cube coordinates alone
            // can under-estimate animated/parented models with remote pivots.
            float[] bp = array3(bone, "pivot");
            minX=Math.min(minX,bp[0]); minY=Math.min(minY,bp[1]); minZ=Math.min(minZ,bp[2]);
            maxX=Math.max(maxX,bp[0]); maxY=Math.max(maxY,bp[1]); maxZ=Math.max(maxZ,bp[2]);
            if (!bone.has("cubes") || !bone.get("cubes").isJsonArray()) continue;
            for (JsonElement cubeElement : bone.getAsJsonArray("cubes")) {
                if (!cubeElement.isJsonObject()) continue;
                JsonObject cube = cubeElement.getAsJsonObject();
                float[] origin = array3(cube, "origin");
                float[] size = array3(cube, "size");
                float inflate = getFloat(cube, "inflate", getFloat(bone, "inflate", 0));
                minX=Math.min(minX, origin[0]-inflate); minY=Math.min(minY, origin[1]-inflate); minZ=Math.min(minZ, origin[2]-inflate);
                maxX=Math.max(maxX, origin[0]+size[0]+inflate); maxY=Math.max(maxY, origin[1]+size[1]+inflate); maxZ=Math.max(maxZ, origin[2]+size[2]+inflate);
            }
        }
        if (!Float.isFinite(minX) || !Float.isFinite(minY) || !Float.isFinite(minZ)) return authoredScale;
        float width=Math.max(.001f,maxX-minX), height=Math.max(.001f,maxY-minY), depth=Math.max(.001f,maxZ-minZ);
        // Conservative player-relative envelopes: imported assets must never dwarf the player.
        // Tight player-relative envelopes. The imported catalogue contains a few
        // oversized source assets; keep wings behind the shoulders and all other
        // accessories inside the silhouette instead of letting them become antlers.
        float maxWidth=14f, maxHeight=16f, maxDepth=8f;
        switch (type) {
            case "hat" -> { maxWidth=11f; maxHeight=11f; maxDepth=8f; }
            case "bodywear" -> { maxWidth=12f; maxHeight=14f; maxDepth=8f; }
            case "pet" -> { maxWidth=10f; maxHeight=12f; maxDepth=8f; }
            case "wings" -> { maxWidth=18f; maxHeight=18f; maxDepth=8f; }
            default -> { }
        }
        float fit=Math.min(1f,Math.min(maxWidth/(width*authoredScale),Math.min(maxHeight/(height*authoredScale),maxDepth/(depth*authoredScale))));
        return authoredScale * clamp(fit, .001f, 1f);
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
