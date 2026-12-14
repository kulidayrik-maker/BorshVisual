package ua.borsh.mixin;

import net.minecraft.client.Keyboard;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.borsh.Borsh;

/** Receives Right Shift before any Screen/widget can consume the key event. */
@Mixin(Keyboard.class)
public abstract class KeyboardMenuMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void borsh$rightShift(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        if (key == GLFW.GLFW_KEY_RIGHT_SHIFT && action == GLFW.GLFW_PRESS) {
            Borsh.toggleMenuHotkey();
        }
    }
}
