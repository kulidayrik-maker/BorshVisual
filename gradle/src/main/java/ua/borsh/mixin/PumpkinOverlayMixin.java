package ua.borsh.mixin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.borsh.Config;

@Mixin(InGameHud.class)
public class PumpkinOverlayMixin {
    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
    private void borsh$hidePumpkin(DrawContext context, Identifier texture, float opacity, CallbackInfo ci) {
        if (Config.ON[38] && texture.getPath().endsWith("pumpkinblur.png")) ci.cancel();
    }
}
