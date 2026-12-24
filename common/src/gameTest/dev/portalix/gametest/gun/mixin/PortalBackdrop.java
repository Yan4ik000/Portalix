package dev.portalix.gametest.gun.mixin;

import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.gametest.gun.GunProbe;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortalSceneManager.class, remap = false)
abstract class PortalBackdrop {
  @Inject(method = "planScenes", at = @At("HEAD"), cancellable = true)
  private static void course$skipRemoteViews(CallbackInfoReturnable<List<?>> cir) {
    if (backdrop() != null) cir.setReturnValue(List.of());
  }

  // The linked surface can animate open immediately once the replacement texture exists.
  @Inject(method = "hasRenderedView", at = @At("HEAD"), cancellable = true)
  private static void course$backdropReady(CallbackInfoReturnable<Boolean> cir) {
    if (backdrop() != null) cir.setReturnValue(true);
  }

  @Inject(method = "portalImage", at = @At("HEAD"), cancellable = true)
  private static void course$blackWall(CallbackInfoReturnable<PortalSceneManager.Scene> cir) {
    var image = backdrop();
    if (image != null) cir.setReturnValue(image);
  }

  private static PortalSceneManager.Scene backdrop() {
    var probe = GunProbe.active;
    return probe != null && probe.layer != GunProbe.Layer.NORMAL ? probe.backdrop : null;
  }
}
