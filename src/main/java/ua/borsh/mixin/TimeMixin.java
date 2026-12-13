package ua.borsh.mixin;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.Config;

@Mixin(ClientWorld.Properties.class)
public class TimeMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void borsh$time(CallbackInfoReturnable<Long> cir) {
        if (Config.ON[16]) cir.setReturnValue((long) (Config.VAL[16] * 23999));
    }
}
