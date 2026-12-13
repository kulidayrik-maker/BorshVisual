package ua.borsh.mixin;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.*;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.Config;

@Mixin(BackgroundRenderer.class)
public class FogMixin {
    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void borsh$fog(Camera camera, BackgroundRenderer.FogType type, Vector4f color, float dist,
                                  boolean thick, float delta, CallbackInfoReturnable<Fog> cir) {
        if (!Config.ON[10] || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        Fog f = cir.getReturnValue();
        int c = Config.color(10);
        float k = type == BackgroundRenderer.FogType.FOG_TERRAIN ? 0.15f + Config.VAL[10] * 1.7f : 1f;
        cir.setReturnValue(new Fog(f.start() * k, f.end() * k, f.shape(),
            (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, f.alpha()));
    }
}
