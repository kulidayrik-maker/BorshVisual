package ua.borsh.mixin;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.borsh.Emotes;
import ua.borsh.Config;

/** Значок BV в списке игроков (Tab). */
@Mixin(PlayerListHud.class)
public class TabBadgeMixin {
    @Inject(method = "getPlayerName(Lnet/minecraft/client/network/PlayerListEntry;)Lnet/minecraft/text/Text;", at = @At("RETURN"), cancellable = true)
    private void borsh$badge(PlayerListEntry entry, CallbackInfoReturnable<Text> cir) { if (Config.ON[104]) cir.setReturnValue(Emotes.withBadge(cir.getReturnValue())); }
}
