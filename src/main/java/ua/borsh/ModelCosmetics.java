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
import java.util.LinkedHashMap;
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
    // Compare the actual payload, not only mtime/size: two rapid selections can
    // produce same-size files inside one filesystem timestamp tick.
    private static String lastContent;
    private static long lastPoll;
    // Reserve the imported slot as soon as the launcher selection file exists.
    // This prevents legacy wings/pets from flashing underneath the model while
    // its texture is being decoded during the first client ticks.
    private static volatile boolean selectionRequested = Files.isRegularFile(FILE);
    private static JsonObject selected;
    private static NativeImageBackedTexture texture;
    private static Map<String, AnimationTrack> animations = Map.of();
    private static String lastError = "";
    // Parsed once per selected model. The previous renderer rebuilt a bone map and
    // scanned every bone for every parent on every frame (O(n²) traversal).
    private static List<JsonObject> rootBones = List.of();
    private static Map<String, List<JsonObject>> boneChildren = Map.of();
    private static float cachedTextureWidth = 64f, cachedTextureHeight = 64f;

    private static final class Keyframe {
        final float time;
        final float[] value;
        final float[] preValue;
        final String lerpMode;
        final String easing;
        Keyframe(float time, float[] value) { this(time, value, null, "linear", ""); }
        Keyframe(float time, float[] value, float[] preValue, String lerpMode, String easing) {
            this.time = time;
            this.value = value;
            this.preValue = preValue;
            this.lerpMode = lerpMode == null ? "linear" : lerpMode.toLowerCase(Locale.ROOT);
            this.easing = easing == null ? "" : easing;
        }
    }
    private static final class AnimationTrack {
        final float length;
        final boolean loop;
        final Map<String, List<Keyframe>> rotations;
        final Map<String, List<Keyframe>> positions;
        final Map<String, List<Keyframe>> scales;
        AnimationTrack(float length, boolean loop, Map<String, List<Keyframe>> rotations,
                       Map<String, List<Keyframe>> positions, Map<String, List<Keyframe>> scales) {
            this.length = Math.max(.001f, length);
            this.loop = loop;
            this.rotations = rotations;
            this.positions = positions;
            this.scales = scales;
        }
    }
    private ModelCosmetics() {}

    /**
     * True while a valid launcher selection is loading or already rendered.
     * The pending state reserves the slot immediately, so no old static/procedural
     * wearable can overlap the animated imported model during its load window.
     */
    public static boolean isEquipped() { return selected != null || selectionRequested; }

    public static void tick(MinecraftClient mc) {
        if (mc == null) return;
        // Load immediately on the first client tick. Poll more slowly in EXTREME:
        // launcher selections still update, but base64 model files are not reread four times/second.
        int pollInterval = PerformanceOptimizer.extreme() ? 20 : 5;
        if (lastPoll++ % pollInterval != 0) return;
        reloadIfChanged(mc);
    }

    private static void reloadIfChanged(MinecraftClient mc) {
        String raw = null;
        try {
            if (!Files.exists(FILE)) {
                if (selected != null || texture != null || lastContent != null || selectionRequested) clear(mc);
                selectionRequested = false;
                lastContent = null;
                return;
            }
            raw = Files.readString(FILE, StandardCharsets.UTF_8);
            if (raw.equals(lastContent)) return;

            // Selection A -> B is a replacement, never an additional wearable.
            // Drop the previous model and animation state before decoding the new
            // texture so a failed/slow replacement cannot leave A visible beneath B.
            selectionRequested = true;
            clearActiveModel(mc);
            selectionRequested = true;

            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            JsonObject modelJson = root.has("model_json") && root.get("model_json").isJsonObject()
                ? root.getAsJsonObject("model_json") : null;
            if (modelJson == null || !modelJson.has("model") || !modelJson.has("texture")) {
                clear(mc);
                lastContent = raw;
                return;
            }
            selectionRequested = true;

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
            prepareGeometryCache(modelJson);
            animations = parseAnimations(modelJson);
            lastContent = raw;
            lastError = "";

            // The imported 3D model is authoritative. Disable legacy slots in-memory
            // immediately; the launcher also writes their files as zero.
            Borsh.pet = 0;
            Borsh.cosmetic = 0;
            Cosmetics.disableLegacyWings();
            System.out.println("[BorshVisual] Equipped 3D cosmetic id=" + getInt(root, "id", -1)
                + " name=" + getString(root, "name", "unknown"));
        } catch (Exception e) {
            // Never keep rendering the previous model after a failed replacement.
            clear(mc);
            selectionRequested = false;
            lastContent = raw;
            String message = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (!message.equals(lastError)) {
                System.err.println("[BorshVisual] Failed to load selected 3D cosmetic: " + message);
                lastError = message;
            }
        }
    }

    private static void prepareGeometryCache(JsonObject modelJson) {
        List<JsonObject> roots = new ArrayList<>();
        List<JsonObject> boneOrder = new ArrayList<>();
        Map<String, JsonObject> byName = new HashMap<>();
        Map<String, List<JsonObject>> children = new HashMap<>();
        cachedTextureWidth = cachedTextureHeight = 64f;
        try {
            JsonObject model = modelJson.getAsJsonObject("model");
            JsonArray geometries = model.getAsJsonArray("minecraft:geometry");
            if (geometries == null || geometries.isEmpty() || !geometries.get(0).isJsonObject()) {
                rootBones = List.of(); boneChildren = Map.of(); return;
            }
            JsonObject geometry = geometries.get(0).getAsJsonObject();
            JsonObject description = geometry.has("description") && geometry.get("description").isJsonObject()
                ? geometry.getAsJsonObject("description") : new JsonObject();
            cachedTextureWidth = Math.max(1f, getFloat(description, "texture_width", 64));
            cachedTextureHeight = Math.max(1f, getFloat(description, "texture_height", 64));
            JsonArray bones = geometry.has("bones") && geometry.get("bones").isJsonArray()
                ? geometry.getAsJsonArray("bones") : new JsonArray();
            for (JsonElement element : bones) {
                if (!element.isJsonObject()) continue;
                JsonObject bone = element.getAsJsonObject();
                boneOrder.add(bone);
                String name = getString(bone, "name", "");
                if (!name.isEmpty()) byName.put(name, bone);
            }
            for (JsonObject bone : boneOrder) {
                String parent = getString(bone, "parent", "");
                if (parent.isEmpty() || !byName.containsKey(parent)) roots.add(bone);
                else children.computeIfAbsent(parent, key -> new ArrayList<>()).add(bone);
            }
        } catch (RuntimeException ex) {
            roots.clear(); children.clear();
            System.err.println("[BorshVisual] Cosmetic geometry cache skipped: " + ex.getMessage());
        }
        rootBones = List.copyOf(roots);
        Map<String, List<JsonObject>> immutable = new HashMap<>();
        for (var entry : children.entrySet()) immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        boneChildren = Map.copyOf(immutable);
    }

    private static void clearActiveModel(MinecraftClient mc) {
        selected = null;
        animations = Map.of();
        rootBones = List.of();
        boneChildren = Map.of();
        cachedTextureWidth = cachedTextureHeight = 64f;
        try { mc.getTextureManager().destroyTexture(TEXTURE_ID); } catch (Exception ignored) {}
        texture = null;
    }

    private static void clear(MinecraftClient mc) {
        clearActiveModel(mc);
        selectionRequested = false;
    }

    /** Per-model vertical mount correction in blocks; never changes the model scale or slot. */
    private static float wingMountYOffset(int cosmeticId) {
        return switch (cosmeticId) {
            case 136 -> -0.19f; // Jaguar: root pivot sits slightly above the shoulder line.
            case 123 -> -0.34f; // Pulse.
            case 124 -> -0.68f; // Ghoul: unusually high root pivot.
            case 94 -> -0.52f;  // Guard.
            case 99 -> -0.53f;  // Dark.
            case 82 ->  0.22f;  // Fluger: remove the old preview-only downward displacement.
            case 86 -> -0.07f;  // Broya trident.
            case 91, 65 -> -0.03f; // Aquich and Easter.
            case 61 -> -0.24f;  // Angel.
            case 62 -> -0.36f;  // Dragon (includes the previous 0.12 correction).
            case 63 -> -0.34f;  // Diamond (includes the previous 0.12 correction).
            case 64 -> -0.33f;  // Spider.
            case 25 -> -0.22f;  // Aurum.
            default -> 0.0f;
        };
    }

    public static void render(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers,
                              net.minecraft.client.network.ClientPlayerEntity player, boolean thirdPerson) {
        if (!thirdPerson || selected == null || texture == null || player == null || !player.isAlive()) return;
        boolean matricesPushed = false;
        try {
            JsonObject modelJson = selected.getAsJsonObject("model_json");
            // The renderer owns one authoritative document. Refuse malformed roots
            // instead of falling back to a previously selected model.
            if (modelJson == null || !modelJson.has("model") || !modelJson.has("texture")) return;
            if (rootBones.isEmpty()) return;
            float textureWidth = cachedTextureWidth;
            JsonObject textureAnimation = modelJson.has("textureAnimation") && modelJson.get("textureAnimation").isJsonObject()
                ? modelJson.getAsJsonObject("textureAnimation") : null;
            int frameCount = textureAnimation == null ? 1 : Math.max(1, getInt(textureAnimation, "frameCount", 1));
            int frameHeight = textureAnimation == null ? 0 : getInt(textureAnimation, "frameHeight", 0);
            float textureHeight = frameCount > 1 && frameHeight > 0
                ? frameHeight : cachedTextureHeight;
            int frameTime = textureAnimation == null ? 1 : Math.max(1, getInt(textureAnimation, "frameTime", 5));
            int textureFrame = frameCount > 1
                ? (int)((System.currentTimeMillis() / 50L / frameTime) % frameCount) : 0;
            int position = getInt(modelJson, "pos", 1);
            boolean headMounted = position == 2 || "hat".equals(getString(selected, "type", ""));
            AnimationTrack animation = chooseAnimation(player);
            float animationTime = (player.age + mc.getRenderTickCounter().getTickDelta(true)) / 20.0f;
            // Preserve Pulse-authored offsets and per-model scale. Generic bounding-box
            // fitting made pets and wings microscopic and moved them away from their mounts.
            float x = getFloat(modelJson, "x", 0);
            float y = getFloat(modelJson, "y", 0);
            float z = getFloat(modelJson, "z", 0);
            int cosmeticId = getInt(selected, "id", -1);
            String cosmeticType = getString(selected, "type", "");
            boolean wingMounted = "wings".equalsIgnoreCase(cosmeticType);
            boolean petMounted = "pet".equalsIgnoreCase(cosmeticType);
            // IMPORTANT: model_json x/y/z are Pulse's authored body-mount offsets,
            // not launcher-stage coordinates. In particular, most wing rigs use
            // a negative Y offset to move their geometry from the head pivot down
            // onto the shoulder blades. Zeroing Y made Jaguar/Pulse/Fluger/etc.
            // float above the player's head. Keep the per-model offsets intact.
            if (wingMounted) {
                // Normalize only the mount point of the reported misaligned rigs.
                // Values were derived from each model's root-bone pivot so the roots
                // sit around the shoulder-blade line (~1.40 blocks above the feet).
                // The authored scale is deliberately untouched for every wing.
                y += wingMountYOffset(cosmeticId);
                // Spider is intentionally slightly off-centre, but remains a full-size
                // wing attached to the back rather than the companion/pet position.
                if (cosmeticId == 64) x += 0.08f;
            }
            float scale = clamp(getFloat(modelJson, "scale", 1), 0.1f, 3.0f);
            float yaw = getFloat(modelJson, "yaw", 0);
            // Raven's source yaw=90 turned it sideways in the player-mounted
            // renderer. Normalize it to the same forward-facing convention.
            if (petMounted && cosmeticId == 186) yaw = 0.0f;
            // The imported companion models (except Death, whose orientation was
            // already verified in-game) face the opposite local direction from
            // the player-mounted renderer. Correct the whole pet category instead
            // of patching only the handful of names reported by the user.
            if (petMounted && cosmeticId != 192) yaw += 180.0f;
            float pitch = getFloat(modelJson, "pitch", 0);
            float roll = getFloat(modelJson, "roll", 0);
            float age = player.age + mc.getRenderTickCounter().getTickDelta(true);
            boolean deathPet = cosmeticId == 192 && petMounted;

            matrices.push();
            matricesPushed = true;
            float tickDelta = mc.getRenderTickCounter().getTickDelta(true);
            var renderPos = player.getLerpedPos(tickDelta);
            matrices.translate(renderPos.x, renderPos.y, renderPos.z);
            // Use the interpolated entity yaw, not the camera/world axes. Body yaw
            // can remain stale while the local player turns in third person; using
            // the interpolated facing keeps every wing rig attached to the player's
            // back during stationary turns as well as movement.
            float facingYaw = player.getYaw(tickDelta);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - facingYaw));
            // Pulse ModelPosition pos=1 attaches to PlayerEntityModel.body. In the
            // vanilla player renderer the model/body pivot is at entityY + 1.5 blocks.
            // This is a world-space renderer, so reproduce that pivot explicitly; the
            // former 0.75-block fallback placed wings, backpacks and pets near the legs.
            // Head-mounted items share the player head pivot. All 20 wing models
            // use one upper-back anchor; model-specific Pulse Y offsets above place
            // their geometry correctly on the shoulder blades.
            float mountY = headMounted ? 1.5f : (wingMounted ? 1.48f : (position == 1 ? 1.5f : 0.75f));
            matrices.translate(0, mountY, 0);
            // Positive local Z becomes the back side after the entity-facing
            // rotation above. A small common offset seats wing roots against the
            // torso; per-model Z offsets remain available for individual geometry.
            if (wingMounted) matrices.translate(0, 0, 0.10f);
            if (deathPet) {
                // A gentle companion hover remains visible even if a future catalogue
                // revision omits its Bedrock animation payload.
                matrices.translate(0, (float)Math.sin(age * 0.14f) * 0.025f, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float)Math.sin(age * 0.055f) * 2.5f));
            }
            if (headMounted) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(player.getHeadYaw() - player.getBodyYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(player.getPitch()));
            }
            matrices.translate(x, y + (headMounted || wingMounted ? 0f : -0.3f), z);
            // Match Pulse's original transform order: roll(Z) -> yaw(Y) -> pitch(X).
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
            matrices.scale(scale, scale, scale);

            VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE_ID));
            for (JsonObject bone : rootBones) {
                renderBone(out, matrices, bone, boneChildren, textureWidth, textureHeight,
                    textureFrame, frameCount, animation, animationTime, 0);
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
                                   Map<String, List<JsonObject>> childrenByParent, float tw, float th,
                                   int textureFrame, int frameCount,
                                   AnimationTrack animation, float animationTime, int depth) {
        if (depth > 20 || getBoolean(bone, "neverRender", false)) return;
        matrices.push();
        try {
            String boneName = getString(bone, "name", "");
            float[] animatedPosition = animationPosition(animation, boneName, animationTime);
            // Bedrock animation offsets are authored in model pixels; the world
            // renderer uses blocks, and the model's X axis is mirrored at import.
            matrices.translate(-animatedPosition[0] / 16.0, animatedPosition[1] / 16.0, animatedPosition[2] / 16.0);
            float[] pivot = array3(bone, "pivot");
            matrices.translate(-pivot[0] / 16.0, pivot[1] / 16.0, pivot[2] / 16.0);
            float[] animatedScale = animationScale(animation, boneName, animationTime);
            matrices.scale(animatedScale[0], animatedScale[1], animatedScale[2]);
            float[] rotation = array3(bone, "rotation");
            float[] animated = animationRotation(animation, boneName, animationTime);
            // Pulse's Gecko helper applies rotations in Z → Y → X order.
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation[2] + animated[2]));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-(rotation[1] + animated[1])));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-(rotation[0] + animated[0])));
            matrices.translate(pivot[0] / 16.0, -pivot[1] / 16.0, -pivot[2] / 16.0);
            if (bone.has("cubes") && bone.get("cubes").isJsonArray()) {
                for (JsonElement cube : bone.getAsJsonArray("cubes")) {
                    if (cube.isJsonObject()) renderCube(out, matrices, cube.getAsJsonObject(), bone, tw, th, textureFrame, frameCount);
                }
            }
            String name = getString(bone, "name", "");
            for (JsonObject child : childrenByParent.getOrDefault(name, List.of())) {
                renderBone(out, matrices, child, childrenByParent, tw, th,
                    textureFrame, frameCount, animation, animationTime, depth + 1);
            }
        } finally {
            matrices.pop();
        }
    }

    private static void renderCube(VertexConsumer out, MatrixStack matrices, JsonObject cube,
                                   JsonObject bone, float tw, float th, int textureFrame, int frameCount) {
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
        try {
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
                // Geometry UVs are authored in single-frame pixel coordinates. Map them
                // into the active vertical atlas frame instead of squeezing full-sheet UVs.
                if (frameCount > 1) {
                    for (int i = 0; i < 4; i++) uvs[i][1] = (textureFrame + uvs[i][1]) / frameCount;
                }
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
        } finally {
            matrices.pop();
        }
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
        Map<String, AnimationTrack> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : animationRoot.getAsJsonObject("animations").entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject animation = entry.getValue().getAsJsonObject();
            Map<String, List<Keyframe>> rotations = new HashMap<>();
            Map<String, List<Keyframe>> positions = new HashMap<>();
            Map<String, List<Keyframe>> scales = new HashMap<>();
            if (animation.has("bones") && animation.get("bones").isJsonObject()) {
                for (Map.Entry<String, JsonElement> boneEntry : animation.getAsJsonObject("bones").entrySet()) {
                    if (!boneEntry.getValue().isJsonObject()) continue;
                    JsonObject boneAnimation = boneEntry.getValue().getAsJsonObject();
                    String boneName = animationBoneAlias(getInt(selected, "id", -1), boneEntry.getKey());
                    if (boneName == null) continue;
                    readAnimationChannel(boneAnimation, "rotation", boneName, rotations);
                    readAnimationChannel(boneAnimation, "position", boneName, positions);
                    readAnimationChannel(boneAnimation, "scale", boneName, scales);
                }
            }
            float latestKeyframe = Math.max(latestKeyframeTime(rotations),
                Math.max(latestKeyframeTime(positions), latestKeyframeTime(scales)));
            float length = Math.max(getFloat(animation, "animation_length", 0.0f), latestKeyframe);
            if (!(length > 0.0f) || !Float.isFinite(length)) length = 1.0f;
            boolean loop = getBoolean(animation, "loop", true);
            if (!rotations.isEmpty() || !positions.isEmpty() || !scales.isEmpty()) {
                AnimationTrack track = new AnimationTrack(length, loop, rotations, positions, scales);
                String fullName = entry.getKey().toLowerCase(Locale.ROOT);
                result.put(fullName, track);
                // Pulse/Bedrock exports often namespace clips as
                // "animation.<model>.<state>". The game state selector asks for
                // "idle", "moving", "elytra", etc.; expose both keys so every
                // imported model can select its intended clip instead of silently
                // falling back to whichever animation happened to be inserted first.
                String alias = animationAlias(fullName);
                if (!alias.equals(fullName)) result.putIfAbsent(alias, track);
            }
        }
        return result;
    }


    private static float latestKeyframeTime(Map<String, List<Keyframe>> channels) {
        float latest = 0.0f;
        for (List<Keyframe> frames : channels.values()) {
            for (Keyframe frame : frames) latest = Math.max(latest, frame.time);
        }
        return latest;
    }

    private static String animationAlias(String fullName) {
        if (fullName.startsWith("animation.")) {
            int lastDot = fullName.lastIndexOf('.');
            if (lastDot > "animation.".length() && lastDot < fullName.length() - 1)
                return fullName.substring(lastDot + 1);
        }
        return fullName;
    }

    /** The Angel pet's animation export uses two legacy bone names from its previous rig. */
    private static String animationBoneAlias(int cosmeticId, String sourceName) {
        String name = sourceName == null ? "" : sourceName.toLowerCase(Locale.ROOT);
        if (cosmeticId == 45) {
            return switch (name) {
                case "wing_structure2" -> "upper_wing";
                case "wing_structure4" -> "upper_wing2";
                // Angel has no pitchfork bone; its old animation's fork track is stale.
                case "pitchfork" -> null;
                default -> name;
            };
        }
        return name;
    }

    private static void readAnimationChannel(JsonObject boneAnimation, String channel, String boneName,
                                             Map<String, List<Keyframe>> target) {
        if (!boneAnimation.has(channel)) return;
        JsonElement channelElement = boneAnimation.get(channel);
        List<Keyframe> frames = new ArrayList<>();
        if (channelElement.isJsonArray() || (channelElement.isJsonPrimitive() && channelElement.getAsJsonPrimitive().isNumber())) {
            float[] value = rotationValue(channelElement, channel);
            if (value != null) frames.add(new Keyframe(0.0f, value));
        } else if (channelElement.isJsonObject()) {
            for (Map.Entry<String, JsonElement> frameEntry : channelElement.getAsJsonObject().entrySet()) {
                try {
                    float time = Float.parseFloat(frameEntry.getKey());
                    JsonElement raw = frameEntry.getValue();
                    float[] value = rotationValue(raw, channel);
                    float[] preValue = null;
                    String lerpMode = "linear";
                    String easing = "";
                    if (raw != null && raw.isJsonObject()) {
                        JsonObject key = raw.getAsJsonObject();
                        if (key.has("pre")) preValue = rotationValue(key.get("pre"), channel);
                        if (key.has("lerp_mode") && key.get("lerp_mode").isJsonPrimitive())
                            lerpMode = key.get("lerp_mode").getAsString();
                        if (key.has("easing") && key.get("easing").isJsonPrimitive())
                            easing = key.get("easing").getAsString();
                    }
                    if (value != null && Float.isFinite(time) && time >= 0.0f)
                        frames.add(new Keyframe(time, value, preValue, lerpMode, easing));
                } catch (NumberFormatException ignored) {}
            }
        }
        if (!frames.isEmpty()) {
            frames.sort(Comparator.comparingDouble(frame -> frame.time));
            target.put(boneName, frames);
        }
    }

    private static float[] rotationValue(JsonElement element, String channel) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            float value = element.getAsFloat();
            return Float.isFinite(value) ? new float[]{value, value, value} : null;
        }
        if (element.isJsonArray()) {
            JsonArray a = element.getAsJsonArray();
            if (a.size() == 1) {
                float value = a.get(0).getAsFloat();
                return Float.isFinite(value) ? new float[]{value, value, value} : null;
            }
            if (a.size() < 3) return null;
            float[] value = new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
            return Float.isFinite(value[0]) && Float.isFinite(value[1]) && Float.isFinite(value[2]) ? value : null;
        }
        if (element.isJsonObject()) {
            JsonObject o = element.getAsJsonObject();
            if (o.has("post")) return rotationValue(o.get("post"), channel);
            if (o.has("vector")) return rotationValue(o.get("vector"), channel);
            if (o.has("pre")) return rotationValue(o.get("pre"), channel);
        }
        return null;
    }

    private static AnimationTrack chooseAnimation(net.minecraft.client.network.ClientPlayerEntity player) {
        if (animations.isEmpty()) return null;
        var velocity = player.getVelocity();
        boolean moving = velocity.x * velocity.x + velocity.z * velocity.z > 0.003;
        String[] preferred;
        if (player.isSubmergedInWater()) {
            preferred = moving
                ? new String[]{"moving.water", "walking.water", "walk.water", "run.water", "swimming.water", "swimmings.water", "water_deep", "water_surface", "swimming", "swimmings", "water"}
                : new String[]{"idle.water", "main.water", "gui.water", "swimming.water", "swimmings.water", "water_deep", "water_surface", "swimming", "swimmings", "water"};
        } else if (player.isTouchingWater()) {
            preferred = moving
                ? new String[]{"moving.water", "walking.water", "walk.water", "run.water", "swimming.water", "swimmings.water", "water_surface", "swimming", "swimmings", "water"}
                : new String[]{"idle.water", "main.water", "gui.water", "swimming.water", "swimmings.water", "water_surface", "swimming", "swimmings", "water"};
        } else if (player.isGliding()) {
            preferred = new String[]{"elytra", "elytra.sneak", "flying", "fly"};
        } else if (player.isSwimming()) {
            preferred = new String[]{"swimming", "swimmings", "idle.water", "water"};
        } else if (player.isSneaking()) {
            preferred = moving
                ? new String[]{"moving.sneak", "walking.sneak", "walk.sneak", "run.sneak", "sneak", "idle.sneak", "main.sneak"}
                : new String[]{"idle.sneak", "main.sneak", "gui.sneak", "sneak", "idle"};
        } else if (moving) {
            preferred = new String[]{"moving", "walking", "walk", "run"};
        } else {
            preferred = new String[]{"idle", "main", "gui", "anim", "animation", "afk", "4leaf_hat"};
        }
        for (String candidate : preferred) {
            AnimationTrack track = animations.get(candidate.toLowerCase(Locale.ROOT));
            if (track != null) return track;
        }
        // Preserve the model file's declared order for unusual, model-specific clip names.
        return animations.values().iterator().next();
    }

    private static float[] animationRotation(AnimationTrack animation, String boneName, float time) {
        float[] sampled = animationValue(animation, animation == null ? null : animation.rotations,
            boneName, time, new float[]{0, 0, 0});
        if (animation == null || animation.rotations.getOrDefault(boneName.toLowerCase(Locale.ROOT), List.of()).isEmpty()) {
            // Defensive idle motion if an older Death payload has no rotation clips.
            if (selected != null && getInt(selected, "id", -1) == 192 && boneName != null) {
                float phase = time * (float)(Math.PI * 2.0);
                return switch (boneName.toLowerCase(Locale.ROOT)) {
                    case "body" -> new float[]{(float)Math.sin(phase) * 1.4f, 0, 0};
                    case "h_head" -> new float[]{(float)Math.sin(phase * 0.55f) * 3.2f, 0,
                        (float)Math.cos(phase * 0.55f) * 2.2f};
                    case "arm_left" -> new float[]{15, 5 + (float)Math.sin(phase) * 3, 33 + (float)Math.sin(phase * 0.7f) * 7};
                    case "arm_right" -> new float[]{-72, -5, -33 - (float)Math.sin(phase * 0.7f) * 7};
                    case "tail", "tail2" -> new float[]{(float)Math.sin(phase * 0.8f) * 4, 0,
                        (float)Math.cos(phase * 0.8f) * 5};
                    default -> sampled;
                };
            }
        }
        return sampled;
    }

    private static float[] animationPosition(AnimationTrack animation, String boneName, float time) {
        return animationValue(animation, animation == null ? null : animation.positions,
            boneName, time, new float[]{0, 0, 0});
    }

    private static float[] animationScale(AnimationTrack animation, String boneName, float time) {
        return animationValue(animation, animation == null ? null : animation.scales,
            boneName, time, new float[]{1, 1, 1});
    }

    private static float[] animationValue(AnimationTrack animation, Map<String, List<Keyframe>> channel,
                                          String boneName, float time, float[] fallback) {
        if (animation == null || channel == null || boneName == null) return fallback;
        List<Keyframe> frames = channel.get(boneName.toLowerCase(Locale.ROOT));
        if (frames == null || frames.isEmpty()) return fallback;
        float t = animation.loop ? time % animation.length : Math.min(time, animation.length);
        if (t < 0) t += animation.length;
        if (frames.size() == 1) {
            Keyframe only = frames.get(0);
            return t < only.time && only.preValue != null ? only.preValue : only.value;
        }
        int leftIndex = 0, rightIndex = 1;
        float sample = t;
        if (t < frames.get(0).time) {
            if (animation.loop) {
                leftIndex = frames.size() - 1; rightIndex = 0; sample = t + animation.length;
            } else return frames.get(0).preValue != null ? frames.get(0).preValue : frames.get(0).value;
        } else if (t > frames.get(frames.size() - 1).time) {
            if (animation.loop) {
                leftIndex = frames.size() - 1; rightIndex = 0;
            } else return frames.get(frames.size() - 1).value;
        } else {
            for (int i = 0; i < frames.size() - 1; i++) {
                if (t >= frames.get(i).time && t <= frames.get(i + 1).time) {
                    leftIndex = i; rightIndex = i + 1; break;
                }
            }
        }

        Keyframe left = frames.get(leftIndex), right = frames.get(rightIndex);
        float rightTime = right.time;
        if (rightIndex <= leftIndex) rightTime += animation.length;
        float alpha = Math.max(0, Math.min(1, (sample - left.time) / Math.max(0.0001f, rightTime - left.time)));
        float[] start = left.value;
        float[] finish = right.preValue != null ? right.preValue : right.value;
        if ("step".equals(left.lerpMode)) return start;
        if ("easeInOutQuad".equalsIgnoreCase(left.easing))
            alpha = alpha < 0.5f ? 2.0f * alpha * alpha : 1.0f - (float)Math.pow(-2.0f * alpha + 2.0f, 2.0) / 2.0f;

        if ("catmullrom".equals(left.lerpMode)) {
            int prevIndex = leftIndex - 1;
            if (prevIndex < 0) prevIndex = animation.loop ? frames.size() - 1 : leftIndex;
            int nextIndex = rightIndex + 1;
            if (nextIndex >= frames.size()) nextIndex = animation.loop ? 0 : rightIndex;
            Keyframe previous = frames.get(prevIndex), next = frames.get(nextIndex);
            // Catmull-Rom uses the previous key's post-value and the next key's
            // pre-value; the current key's pre-value belongs to the preceding segment.
            float[] p0 = previous.value;
            float[] p1 = start;
            float[] p2 = finish;
            float[] p3 = next.preValue != null ? next.preValue : next.value;
            float a2 = alpha * alpha, a3 = a2 * alpha;
            float[] result = new float[3];
            for (int i = 0; i < 3; i++)
                result[i] = 0.5f * ((2*p1[i]) + (-p0[i]+p2[i])*alpha
                    + (2*p0[i]-5*p1[i]+4*p2[i]-p3[i])*a2
                    + (-p0[i]+3*p1[i]-3*p2[i]+p3[i])*a3);
            return result;
        }
        return new float[]{
            start[0] + (finish[0] - start[0]) * alpha,
            start[1] + (finish[1] - start[1]) * alpha,
            start[2] + (finish[2] - start[2]) * alpha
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
