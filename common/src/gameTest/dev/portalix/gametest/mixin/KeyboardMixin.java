package dev.portalix.gametest.mixin;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyboardHandler.class, priority = 2000)
abstract class KeyboardMixin {
  @Inject(method = {"keyPress", "charTyped"}, at = @At("HEAD"), cancellable = true, require = 2)
  private void discardKeyboardEvent(CallbackInfo ci) {
    ci.cancel();
  }
}
