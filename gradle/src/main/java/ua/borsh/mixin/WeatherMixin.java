package ua.borsh.mixin;
import net.minecraft.client.render.*;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.borsh.Config;

@Mixin(WorldRenderer.class)
public class WeatherMixin {
    @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
    private void borsh$hideWeather(FrameGraphBuilder graph, Vec3d pos, float tickDelta, Fog fog, CallbackInfo ci) {
        if (Config.ON[37]) ci.cancel();
    }
}
