package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumRegionDraws;
import dev.portalix.client.compat.sodium.v08.SodiumRegionViews;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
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
@Mixin(value = RenderRegion.class, priority = 900, remap = false)
abstract class SodiumRegionViewsMixin implements SodiumRegionViews {
  @Shadow @Final private Map<TerrainRenderPass, MultiDrawBatch> cachedBatches;
  @Unique private final SodiumRegionDraws<MultiDrawBatch> portalix$views = new SodiumRegionDraws<>(
      (RenderRegion) (Object) this, MultiDrawBatch::new, MultiDrawBatch::clear, MultiDrawBatch::delete);

  @Unique
  private static LevelRenderer portalix$renderer() {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view != null) return view.renderer;
    return PortalSceneManager.isPortalView() && IrisShaders.shadowPass() ? Minecraft.getInstance().levelRenderer : null;
  }

  @Inject(method = "getRenderList", at = @At("HEAD"), cancellable = true)
  private void portalix$viewList(CallbackInfoReturnable<ChunkRenderList> callback) {
    var renderer = portalix$renderer();
    if (renderer != null) callback.setReturnValue(portalix$views.list(renderer));
  }

  @Inject(method = "getCachedBatch", at = @At("HEAD"), cancellable = true)
  private void portalix$viewBatch(TerrainRenderPass pass, CallbackInfoReturnable<MultiDrawBatch> callback) {
    var renderer = portalix$renderer();
    if (renderer != null) callback.setReturnValue(portalix$views.batch(renderer, pass));
  }

  @Inject(method = "clearCachedBatchFor", at = @At("HEAD"), cancellable = true)
  private void portalix$invalidatePass(TerrainRenderPass pass, CallbackInfo callback) {
    var view = SodiumSceneView.ACTIVE.orElse(null);
    if (view == null) {
      portalix$views.invalidateAll(pass);
    } else {
      portalix$views.invalidateView(view.renderer, pass);
      callback.cancel();
    }
  }

  // Iris redirects mesh uploads to its own clear method when installed.
  @Inject(method = {"clearAllCachedBatches", "iris$forceClearAllBatches"}, at = @At("HEAD"), require = 1, allow = 2)
  private void portalix$invalidateBatches(CallbackInfo callback) {
    portalix$views.invalidateAll();
  }

  @Override
  public void portalix$invalidateView() {
    var renderer = portalix$renderer();
    if (renderer != null) portalix$views.invalidateView(renderer);
    else cachedBatches.values().forEach(MultiDrawBatch::clear);
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$deleteViews(CallbackInfo callback) {
    portalix$views.close();
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    portalix$views.release(renderer);
  }

  @Override
  public void portalix$invalidateAll(TerrainRenderPass pass) {
    var primary = cachedBatches.get(pass);
    if (primary != null) primary.clear();
    portalix$views.invalidateAll(pass);
  }
}
