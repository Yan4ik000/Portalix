package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.particle.CarryParticleRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CarryParticleRenderer.class, remap = false)
abstract class CarryBeamIsolation {
  @Inject(method = "hand", at = @At("HEAD"), cancellable = true)
  private static void course$animationOnly(CallbackInfo ci) {
    var probe = GunProbe.active;
    if (probe != null && probe.response != null) ci.cancel();
  }
}
