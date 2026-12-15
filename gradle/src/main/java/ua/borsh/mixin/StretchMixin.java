package ua.borsh.mixin;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.Config;

@Mixin(GameRenderer.class)
public class StretchMixin {
    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
    private void borsh$stretch(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        if (!Config.ON[24]) return;
        Matrix4f m = cir.getReturnValue();
        m.m00(m.m00() * (1f - Config.VAL[24] * 0.4f));
    }
}
