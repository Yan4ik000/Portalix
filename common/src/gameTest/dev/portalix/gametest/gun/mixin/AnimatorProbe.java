package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.gun.animation.GunAnimationClip;
import dev.portalix.client.gun.animation.GunAnimator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GunAnimator.class, remap = false)
abstract class AnimatorProbe {
  @Inject(method = "play", at = @At("RETURN"))
  private void course$clip(GunAnimationClip selected, CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe != null && (Object) this == PortalixClient.localAnimation()) probe.animation(selected);
  }
}
