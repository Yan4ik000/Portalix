package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.placement.BlockPortalPlacement;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockPortalPlacement.class, remap = false)
abstract class PlacementIsolation {
  @Inject(method = "find", at = @At("HEAD"), cancellable = true)
  private static void course$invalidSurface(CallbackInfoReturnable<Optional<PortalEndpoint>> cir) {
    var probe = GunProbe.active;
    if (probe != null && probe.beam) cir.setReturnValue(Optional.empty());
  }
}
