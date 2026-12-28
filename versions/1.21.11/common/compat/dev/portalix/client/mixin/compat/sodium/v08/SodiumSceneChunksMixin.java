package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.textures.GpuSampler;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.v08.SharedSodiumTerrain;
import dev.portalix.client.compat.sodium.v08.SodiumPortalIndices;
import dev.portalix.client.compat.sodium.v08.SodiumPrimaryView;
import dev.portalix.client.compat.sodium.v08.SodiumViewCamera;
import dev.portalix.client.compat.sodium.v08.SodiumViewSortTask;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.CameraMovement;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = SodiumWorldRenderer.class, remap = false)
abstract class SodiumSceneChunksMixin implements SodiumPrimaryView {
  @Shadow private RenderSectionManager renderSectionManager;
  @Shadow private FogParameters lastFogParameters;
  @Shadow private Vector3d lastCameraPos;

  @Unique private final Map<LevelRenderer, FogParameters> portalix$fog = new IdentityHashMap<>();
  @Unique private long portalix$chunkEventsFrame = Long.MIN_VALUE;
  @Unique private FogParameters portalix$primaryFog;
  @Unique private Vector3d portalix$shadowPosition;

  @Shadow
  private void processChunkEvents() {
    throw new AssertionError();
  }

  @Inject(method = "processChunkEvents", at = @At("HEAD"), cancellable = true)
  private void portalix$eventsOnce(CallbackInfo callback) {
    long frame = PortalFrameTerrainBudget.frame();
    if (portalix$chunkEventsFrame == frame && portalix$multipleViews()) callback.cancel();
    else portalix$chunkEventsFrame = frame;
  }

  @WrapMethod(method = "setupTerrain")
  private void portalix$prepareShadow(Camera camera, Viewport viewport, FogParameters fog,
      boolean spectator, boolean immediate, @Coerce Object matrices, Operation<Void> original) {
    if (IrisShaders.shadowPass() && portalix$multipleViews()) {
      processChunkEvents();
      // Sodium uses the same position for graph invalidation and translucent sorting.
      // Keep shadow-to-shadow motion for culling without moving the primary sort origin.
      var primaryPosition = lastCameraPos;
      lastCameraPos = portalix$shadowPosition;
      try {
        ((SharedSodiumTerrain) renderSectionManager).portalix$prepareShadow(() ->
            original.call(camera, viewport, fog, spectator, immediate, matrices));
      } finally {
        portalix$shadowPosition = lastCameraPos;
        lastCameraPos = primaryPosition;
      }
    } else {
      original.call(camera, viewport, fog, spectator, immediate, matrices);
      if (!PortalSceneManager.isPortalView() && !IrisShaders.shadowPass()) portalix$primaryFog = lastFogParameters;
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
  private void portalix$setupView(Camera camera, Viewport viewport, FogParameters fog,
      boolean spectator, boolean immediate, @Coerce Object matrices, CallbackInfo callback) {
    if (!PortalSceneManager.isPortalView() || IrisShaders.shadowPass()) return;
    var renderer = Minecraft.getInstance().levelRenderer;
    processChunkEvents();
    ((SharedSodiumTerrain) renderSectionManager).portalix$prepareView(renderer, camera, viewport, fog, spectator);
    portalix$fog.put(renderer, fog);
    PortalFrameTerrainBudget.claim(renderer).finish();
    callback.cancel();
  }

  @Inject(method = "updateFogColor", at = @At("HEAD"), cancellable = true)
  private void portalix$isolatedFogColor(Vector4f color, CallbackInfo callback) {
    if (PortalSceneManager.isPortalView() && !IrisShaders.shadowPass()) callback.cancel();
  }

  @WrapMethod(method = "drawChunkLayer")
  private void portalix$drawView(ChunkSectionLayerGroup group, ChunkRenderMatrices matrices,
      double x, double y, double z, GpuSampler sampler, Operation<Void> original) {
    var fog = PortalSceneManager.isPortalView() && !IrisShaders.shadowPass()
        ? portalix$fog.get(Minecraft.getInstance().levelRenderer) : null;
    if (fog == null) {
      original.call(group, matrices, x, y, z, sampler);
      return;
    }
    var previous = lastFogParameters;
    try {
      lastFogParameters = fog;
      original.call(group, matrices, x, y, z, sampler);
    } finally {
      lastFogParameters = previous;
    }
  }

  @Inject(method = {"unloadLevel", "initRenderer"}, at = @At("HEAD"))
  private void portalix$clearViews(CallbackInfo callback) {
    portalix$fog.clear();
    portalix$shadowPosition = null;
    portalix$chunkEventsFrame = Long.MIN_VALUE;
    portalix$primaryFog = null;
  }

  @Override
  public void portalix$restorePrimary() {
    if (portalix$primaryFog != null) lastFogParameters = portalix$primaryFog;
  }

  @Override
  public void portalix$exchangePrimary(LevelRenderer renderer) {
    if (renderSectionManager != null) {
      ((SharedSodiumTerrain) renderSectionManager).portalix$exchangePrimary(renderer);
    }
  }

  @Override
  public boolean portalix$primaryOccluderReady(SodiumViewCamera camera, BlockPos wall) {
    return renderSectionManager != null
        && ((SharedSodiumTerrain) renderSectionManager).portalix$primaryOccluderReady(camera, wall);
  }

  @Override
  public boolean portalix$meshesReady(LevelRenderer renderer, SodiumViewCamera camera) {
    return renderSectionManager != null
        && ((SharedSodiumTerrain) renderSectionManager).portalix$meshesReady(renderer, camera);
  }

  @Override
  public boolean portalix$primaryOccludes(SodiumViewCamera camera, AABB bounds) {
    return renderSectionManager != null && ((SharedSodiumTerrain) renderSectionManager).portalix$occludes(camera, bounds);
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    portalix$fog.remove(renderer);
    SodiumPortalIndices.close(renderer);
    if (renderSectionManager != null) ((SharedSodiumTerrain) renderSectionManager).portalix$releaseView(renderer);
  }

  @Override
  public void portalix$retargetView(LevelRenderer renderer) {
    portalix$releaseView(renderer);
  }

  @Override
  public void portalix$invalidateOcclusion() {
    if (renderSectionManager == null) return;
    renderSectionManager.markGraphDirty();
    ((SharedSodiumTerrain) renderSectionManager).portalix$invalidateViews();
  }

  @Override
  public void portalix$queueSort(SodiumViewSortTask task) {
    ((SharedSodiumTerrain) renderSectionManager).portalix$queueSort(task);
  }
}
