package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.particle.PortalParticleEffect;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalParticleEffect.class, remap = false)
abstract class ParticleLayer {
  @Inject(method = "geometry", at = @At("HEAD"), cancellable = true)
  private void course$hideParticles(CallbackInfoReturnable<List<?>> cir) {
    var probe = GunProbe.active;
    if (probe != null && probe.layer == GunProbe.Layer.SURFACE) cir.setReturnValue(List.of());
  }
}
