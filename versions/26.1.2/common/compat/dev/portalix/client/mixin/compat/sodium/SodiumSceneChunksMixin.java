package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SharedSodiumTerrain;
import dev.portalix.client.compat.sodium.SodiumPrimaryView;
import dev.portalix.client.compat.sodium.SodiumTerrainCulling;
import dev.portalix.client.compat.sodium.SodiumViewCulling;
import dev.portalix.client.compat.sodium.SodiumViewSortTask;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import it.unimi.dsi.fastutil.longs.LongCollection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.CameraMovement;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumSceneChunksMixin implements SodiumPrimaryView {
  @Shadow private ClientLevel level;
  @Shadow private RenderSectionManager renderSectionManager;

  @Shadow private UniformBufferManager uniformBufferManager;

  @Unique private FogParameters portalix$primaryFog;
  @Unique private LevelRenderer portalix$primaryRenderer;
  @Shadow private FogParameters lastFogParameters;
  @Shadow private Vector3d lastCameraPos;
  @Unique private Vector3d portalix$shadowPosition;

  @Inject(method = "setLevel", at = @At("HEAD"))
  private void portalix$levelChange(ClientLevel next, CallbackInfo ci) {
    if (next != level) {
      portalix$primaryFog = null;
      portalix$shadowPosition = null;
    }
  }

  @WrapOperation(
      method = "initRenderer",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker;forEachChunk(Lit/unimi/dsi/fastutil/longs/LongCollection;Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker$ChunkEventHandler;)V"))
  private void portalix$initialChunks(
      LongCollection ready, ChunkTracker.ChunkEventHandler handler, Operation<Void> original) {
    if (!ready.isEmpty()) renderSectionManager.beforeSectionUpdates();
    original.call(ready, handler);
  }

  @WrapMethod(method = "setupTerrain")
  private void portalix$shadowCamera(Camera camera, Viewport viewport, FogParameters fog,
      boolean spectator, boolean immediate, Matrix4f matrix, Operation<Void> original) {
    if (!IrisShaders.shadowPass() || !portalix$multipleViews()) {
      original.call(camera, viewport, fog, spectator, immediate, matrix);
      return;
    }
    // A shadow pass can run between two main views. Preserve Sodium's sort origin across it.
    var primary = lastCameraPos;
    lastCameraPos = portalix$shadowPosition;
    try {
      original.call(camera, viewport, fog, spectator, immediate, matrix);
    } finally {
      portalix$shadowPosition = lastCameraPos;
      lastCameraPos = primary;
    }
  }

  @WrapWithCondition(method = "setupTerrain", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;processGFNIMovement(Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/CameraMovement;)V"))
  private boolean portalix$sortPrimaryMovement(RenderSectionManager manager, CameraMovement movement) {
    return !IrisShaders.shadowPass() || !portalix$multipleViews();
  }

  @Unique
  private static boolean portalix$multipleViews() {
    return PortalSceneManager.isPortalView() || PortalFrameTerrainBudget.hasRemoteWork();
  }

  @Inject(method = "setupTerrain", at = @At("HEAD"), cancellable = true)
  private void portalix$sceneCamera(
      Camera camera,
      Viewport viewport,
      FogParameters fog,
      boolean terrainFlag,
      boolean immediate,
      Matrix4f matrix,
      CallbackInfo ci) {
    if (IrisShaders.shadowPass()) return;
    if (PortalSceneManager.isPortalView()) {
      lastFogParameters = fog;
      uniformBufferManager.prepareFrame();
      ((SharedSodiumTerrain) renderSectionManager)
          .portalix$portalView(camera, viewport, fog, SodiumTerrainCulling.enabled(level, camera, terrainFlag));
      PortalFrameTerrainBudget.claim(Minecraft.getInstance().levelRenderer).finish();
      ci.cancel();
    } else {
      portalix$primaryFog = fog;
      portalix$primaryRenderer = Minecraft.getInstance().levelRenderer;
    }
  }

  @Inject(method = "setupTerrain", at = @At("RETURN"))
  private void portalix$shadowDemand(
      Camera camera, Viewport viewport, FogParameters fog, boolean culling, boolean immediate,
      Matrix4f matrix, CallbackInfo ci) {
    if (IrisShaders.shadowPass())
      ((SharedSodiumTerrain) renderSectionManager).portalix$queueShadowView();
    else PortalFrameTerrainBudget.claim(Minecraft.getInstance().levelRenderer).finish();
  }

  @Override
  public void portalix$invalidateOcclusion() {
    if (renderSectionManager != null) renderSectionManager.markGraphDirty();
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    if (renderSectionManager != null) ((SharedSodiumTerrain) renderSectionManager).portalix$releaseView(renderer);
  }

  @Override
  public void portalix$retargetView(LevelRenderer renderer) {
    if (renderSectionManager != null)
      ((SodiumViewCulling) renderSectionManager).portalix$releaseCulling(renderer);
  }

  @Override
  public void portalix$queueSort(SodiumViewSortTask task) {
    ((SharedSodiumTerrain) renderSectionManager).portalix$queueSort(task);
  }

  @Override
  public void portalix$restorePrimary() {
    // Warmup can park Sodium's initial lists before the first primary camera has supplied fog.
    if (renderSectionManager != null) ((SharedSodiumTerrain) renderSectionManager).portalix$restorePrimary();
    if (portalix$primaryFog != null) {
      lastFogParameters = portalix$primaryFog;
      uniformBufferManager.prepareFrame();
    }
  }

  @Override
  public void portalix$exchangePrimary(LevelRenderer renderer) {
    if (renderSectionManager != null)
      ((SharedSodiumTerrain) renderSectionManager).portalix$exchangePrimary(renderer);
  }

  @Override
  public boolean portalix$meshesReady(LevelRenderer renderer, CameraRenderState camera) {
    return renderSectionManager != null
        && ((SodiumViewCulling) renderSectionManager)
            .portalix$viewMeshesReady(renderer, camera, renderer == portalix$primaryRenderer);
  }

  @Override
  public boolean portalix$primaryOccludes(CameraRenderState camera, AABB bounds) {
    return renderSectionManager != null
        && ((SodiumViewCulling) renderSectionManager).portalix$primaryOccludes(camera, bounds);
  }

  @Inject(method = "endFrame", at = @At("HEAD"), cancellable = true, require = 0)
  private void portalix$finishFrameOnce(CallbackInfo ci) {
    if (PortalSceneManager.isPortalView()) ci.cancel();
  }

  @WrapOperation(method = "processChunkEvents", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker;forEachEvent(Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker$ChunkEventHandler;Lnet/caffeinemc/mods/sodium/client/render/chunk/map/ChunkTracker$ChunkEventHandler;)V"))
  private void portalix$chunkEvents(ChunkTracker tracker, ChunkTracker.ChunkEventHandler load,
      ChunkTracker.ChunkEventHandler unload, Operation<Void> original) {
    var removals = ((SodiumChunkEventsMixin) tracker).portalix$unloadQueue();
    if (removals.isEmpty() || !PortalFrameTerrainBudget.hasRemoteWork() && !PortalSceneManager.limitedTerrain()) {
      original.call(tracker, load, unload);
      return;
    }
    ((SharedSodiumTerrain) renderSectionManager).portalix$unloadChunks(
        removals, unload, batched -> original.call(tracker, load, batched));
  }
}
