package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.particle.GunIndicatorRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = GunIndicatorRenderer.class, remap = false)
abstract class IndicatorProbe {
  @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true, ordinal = 0)
  private static int course$indicatorColor(int rgb) {
    var probe = GunProbe.active;
    if (probe != null) probe.light(rgb);
    return rgb;
  }
}
