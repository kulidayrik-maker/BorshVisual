package ua.borsh.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.ModelCosmetics;

/** Подставляет плащ из каталога Pulse (мой и друзей) вместо обычного. */
@Mixin(AbstractClientPlayerEntity.class)
public class CapeMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void borsh$cape(CallbackInfoReturnable<SkinTextures> cir) {
        Identifier cape = ModelCosmetics.capeFor((AbstractClientPlayerEntity) (Object) this);
        if (cape == null) return;
        SkinTextures s = cir.getReturnValue();
        cir.setReturnValue(new SkinTextures(s.texture(), s.textureUrl(), cape, cape, s.model(), s.secure()));
    }
}
