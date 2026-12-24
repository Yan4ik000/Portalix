package dev.portalix.gametest.gun.mixin;

import dev.portalix.gametest.gun.GunProbe;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalSurfaceMesh.class, remap = false)
abstract class SurfaceLayer {
  @Inject(method = "mesh", at = @At("HEAD"), cancellable = true)
  private void course$hideSurface(CallbackInfoReturnable<List<?>> cir) {
    var probe = GunProbe.active;
    if (probe != null && probe.layer == GunProbe.Layer.PARTICLES) cir.setReturnValue(List.of());
  }
}
