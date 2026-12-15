package ua.borsh.mixin;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.borsh.PoseApply;

@Mixin(BipedEntityModel.class)
public class PoseMixin {
    @Unique private boolean borsh$dirty;

    // модель одна на всех игроков, поэтому после своей позы возвращаем её в исходное положение
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("HEAD"))
    private void borsh$before(BipedEntityRenderState state, CallbackInfo ci) {
        if (!borsh$dirty) return;
        borsh$dirty = false;
        PoseApply.reset((BipedEntityModel<?>) (Object) this);
    }

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("RETURN"))
    private void borsh$after(BipedEntityRenderState state, CallbackInfo ci) {
        if (PoseApply.apply((BipedEntityModel<?>) (Object) this, state)) borsh$dirty = true;
    }
}
