package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.irisshaders.iris.mixinterface.ShadowRenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderRegion.class, remap = false)
abstract class IrisSodiumBatchScopeMixin {
  @Inject(method = {"getRenderList", "getCachedBatch"}, at = @At("HEAD"))
  private void portalix$selectPassCache(CallbackInfoReturnable<?> ci) {
    if (SodiumSceneView.ACTIVE.isBound()) return;
    // Iris 1.10 switches both caches on recull. A portal may reuse its lists after a shadow pass.
    var region = (ShadowRenderRegion) this;
    if (IrisShaders.shadowPass()) region.swapToShadowRenderList();
    else region.swapToRegularRenderList();
  }

  @Inject(method = "refreshIndexedTesselation", at = @At("RETURN"))
  private void portalix$invalidateRelocatedIndices(CallbackInfo ci) {
    // Portal sorting can resize the shared arena while ordinary and shadow batches are parked.
    if (SodiumSceneView.ACTIVE.isBound()) ((ShadowRenderRegion) this).iris$forceClearAllBatches();
  }
}
