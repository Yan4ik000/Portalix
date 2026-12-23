package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumTerrainIntegration;
import dev.portalix.client.compat.sodium.SodiumVisibility;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = OcclusionCuller.class, remap = false)
abstract class SodiumVisibilityMixin {
  // The visitor interface changed between Sodium 0.6 and 0.8.
  @Inject(method = "findVisible", at = @At("HEAD"), cancellable = true)
  private void portalix$reuse(@Coerce Object visitor, Viewport viewport, float distance,
      boolean occlusion, int frame, CallbackInfo ci) {
    if (visitor instanceof SodiumVisibility.Collector collector
        && SodiumTerrainIntegration.replay(collector, viewport, distance, occlusion, frame)) ci.cancel();
  }

  @Inject(method = "findVisible", at = @At("RETURN"))
  private void portalix$finish(CallbackInfo ci) {
    SodiumTerrainIntegration.finishTraversal();
  }
}
