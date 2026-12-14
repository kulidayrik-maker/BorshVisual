package ua.borsh.mixin;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.borsh.Config;

@Mixin(InGameOverlayRenderer.class)
public class AntiFireMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private static void borsh$hideFire(MatrixStack matrices, VertexConsumerProvider consumers, CallbackInfo ci) {
        if (Config.ON[35]) ci.cancel();
    }
}
