package dev.portalix.test.client.mixin;

import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.portal.PortalLink;
import dev.portalix.test.client.PortalTerrainUploadProbe;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.portalix.client.portal.scene.PortalRenderScene", remap = false)
abstract class RegressionPortalTerrainFrameMixin {
  @Shadow @Final MinecraftSceneRenderer rendering;
  @Shadow List<PortalLink> path;
  @Unique private long portalix$extractionNanos;

  @Inject(method = "extract", at = @At("HEAD"))
  private void portalix$extracting(DeltaTracker delta, CallbackInfo callback) {
    portalix$extractionNanos = PortalTerrainUploadProbe.extractionStarted();
  }

  @Inject(method = "render", at = @At(value = "INVOKE", target =
      "Ldev/portalix/client/portal/scene/PortalRenderScene;updateCompleteness()V"))
  private void portalix$rendered(DeltaTracker delta, CallbackInfo callback) {
    if (portalix$extractionNanos == 0) return;
    // The native queue can empty while its worker still owns the next mesh.
    boolean terrainReady = !PortalTerrainUploadProbe.waitsForSettledTerrain()
        || !PortalTerrainBackend.usesVanillaChunkEvents()
        || PortalTerrainBackend.meshesReady(rendering.renderer(), rendering.state().cameraRenderState);
    PortalTerrainUploadProbe.rendered(path, portalix$extractionNanos, terrainReady);
  }
}
