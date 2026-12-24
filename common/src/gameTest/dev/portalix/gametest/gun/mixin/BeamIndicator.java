package dev.portalix.gametest.gun.mixin;

import dev.portalix.client.gun.render.PortalGunItemRenderer;
import dev.portalix.gametest.gun.GunProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = PortalGunItemRenderer.class, remap = false)
abstract class BeamIndicator {
  // Only the hand sees an energized gun. The real portal registry must stay empty on rejection.
  @ModifyArgs(method = "hand", at = @At(value = "INVOKE",
      target = "Ldev/portalix/client/gun/animation/GunAnimator;synchronizePortals(IZ)V"))
  private static void course$showLastShot(Args args) {
    var probe = GunProbe.active;
    if (probe == null || probe.indicatorMask == 0) return;
    args.set(0, probe.indicatorMask);
    args.set(1, probe.indicatorMask == 2);
  }
}
