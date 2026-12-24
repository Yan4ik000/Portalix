package dev.portalix.gametest.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Focus changes poll the device directly, bypassing KeyboardHandler. Leave logical key mappings
// available to the test, but never capture or recenter the user's desktop pointer.
@Mixin(InputConstants.class)
abstract class PhysicalInputMixin {
  @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
  private static void ignorePhysicalKeys(CallbackInfoReturnable<Boolean> ci) {
    ci.setReturnValue(false);
  }

  @Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true, require = 2)
  private static void keepCursorFree(CallbackInfo ci) {
    ci.cancel();
  }
}
