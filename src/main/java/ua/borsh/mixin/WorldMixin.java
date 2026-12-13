package ua.borsh.mixin;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.Config;

@Mixin(ClientWorld.class)
public class WorldMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void borsh$sky(Vec3d pos, float delta, CallbackInfoReturnable<Integer> cir) {
        if (Config.ON[9]) cir.setReturnValue(0xFF000000 | Config.color(9));
    }
}
