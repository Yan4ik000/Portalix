package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.v08.SodiumRegionView;
import dev.portalix.client.compat.sodium.v08.SodiumRegionViews;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class SodiumRegionViewsMixin implements SodiumRegionViews {
  @Shadow @Final private Map<TerrainRenderPass, MultiDrawBatch> cachedBatches;
  @Unique private final Map<LevelRenderer, SodiumRegionView> portalix$views = new IdentityHashMap<>();

  @Inject(method = "getRenderList", at = @At("HEAD"), cancellable = true)
  private void portalix$viewList(CallbackInfoReturnable<ChunkRenderList> callback) {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view != null) callback.setReturnValue(portalix$view(view.renderer).list());
  }

  @Inject(method = "getCachedBatch", at = @At("HEAD"), cancellable = true)
  private void portalix$viewBatch(TerrainRenderPass pass, CallbackInfoReturnable<MultiDrawBatch> callback) {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view == null) return;
    callback.setReturnValue(portalix$view(view.renderer).batch(pass));
  }

  @Inject(method = "clearCachedBatchFor", at = @At("HEAD"), cancellable = true)
  private void portalix$invalidatePass(TerrainRenderPass pass, CallbackInfo callback) {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view == null) {
      portalix$views.values().forEach(region -> region.invalidate(pass));
    } else {
      var region = portalix$views.get(view.renderer);
      if (region != null) region.invalidate(pass);
      callback.cancel();
    }
  }

  @Inject(method = "clearAllCachedBatches", at = @At("HEAD"), cancellable = true)
  private void portalix$invalidateBatches(CallbackInfo callback) {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view == null) {
      portalix$views.values().forEach(SodiumRegionView::invalidate);
    } else {
      var region = portalix$views.get(view.renderer);
      if (region != null) region.invalidate();
      callback.cancel();
    }
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$deleteViews(CallbackInfo callback) {
    portalix$views.values().forEach(SodiumRegionView::close);
    portalix$views.clear();
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    var view = portalix$views.remove(renderer);
    if (view != null) view.close();
  }

  @Override
  public void portalix$invalidateAll(TerrainRenderPass pass) {
    var primary = cachedBatches.get(pass);
    if (primary != null) primary.clear();
    portalix$views.values().forEach(view -> view.invalidate(pass));
  }

  @Unique
  private SodiumRegionView portalix$view(LevelRenderer renderer) {
    return portalix$views.computeIfAbsent(renderer, ignored -> new SodiumRegionView((RenderRegion) (Object) this));
  }
}
