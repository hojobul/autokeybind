package io.hojobul.autokeybind.mixin;

import io.hojobul.autokeybind.client.ModifierDispatcher;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Event-driven (not tick-polled) hook so short taps are never missed. It only cancels the
 * event when an exact, user-assigned modifier combination matched; every other key press
 * flows through vanilla untouched.
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void autokeybind$keyPress(long handle, int action, KeyEvent event, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (handle != 0L && handle == mc.getWindow().handle() && ModifierDispatcher.onKey(mc, action, event)) {
            ci.cancel();
        }
    }
}
