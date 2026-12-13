package ua.borsh.mixin;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.*;

@Mixin(GameRenderer.class)
public class ZoomMixin {
    @Unique private float borsh$zoom = 1f;

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void borsh$fov(Camera camera, float delta, boolean changing, CallbackInfoReturnable<Float> cir) {
        if (!changing) return;
        float target = Config.ON[12] && Borsh.zoom.isPressed() ? 0.6f - Config.VAL[12] * 0.5f : 1f;
        borsh$zoom += (target - borsh$zoom) * 0.15f;
        cir.setReturnValue(cir.getReturnValueF() * borsh$zoom);
    }
}
