package dev.portalix.gametest.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
abstract class FrameLimitMixin {
  // Keep the configured limit even after long periods without hardware input or when minimized.
  @Inject(method = "getThrottleReason", at = @At("HEAD"), cancellable = true)
  private void keepConfiguredLimit(CallbackInfoReturnable<FramerateThrottleReason> ci) {
    ci.setReturnValue(FramerateThrottleReason.NONE);
  }
}
