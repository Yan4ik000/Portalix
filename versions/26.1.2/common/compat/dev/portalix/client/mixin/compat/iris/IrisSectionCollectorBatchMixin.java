package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.mixinterface.ShadowRenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderRegion.class, priority = 900, remap = false)
abstract class IrisSectionCollectorBatchMixin {
  @Inject(method = "refreshIndexedTesselation", at = @At("RETURN"))
  private void portalix$invalidateRelocatedIndices(CallbackInfo ci) {
    // Portal sorting can resize the shared arena while ordinary and shadow batches are parked.
    if (SodiumSceneView.ACTIVE.isBound()) ((ShadowRenderRegion) this).iris$forceClearAllBatches();
  }
}
