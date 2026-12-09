package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumArenaBatch;
import dev.portalix.client.compat.sodium.SodiumIndexAllocation;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import dev.portalix.client.compat.sodium.SodiumRegionBuffers;
import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.gpu.arena.PendingUpload;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.util.NativeBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class SodiumRegionBuffersMixin implements SodiumRegionBuffers {
  @Override
  public PendingUpload portalix$pendingUpload(NativeBuffer data) {
    return new PendingUpload(data, SodiumPortalIndices.OWNER);
  }

  @Override
  public SodiumIndexAllocation portalix$allocation(PendingUpload upload) {
    return (SodiumIndexAllocation) (Object) upload.getResult();
  }

  @Override
  public void portalix$upload(Stream<PendingUpload> uploads) {
    var region = (RenderRegion) (Object) this;
    if (region.getResources().getIndexAllocator().upload(uploads)) region.onIndexBufferChange();
  }

  @Override
  public void portalix$releaseBuffers(Runnable release) {
    var resources = ((RenderRegion) (Object) this).getResources();
    if (resources == null) {
      release.run();
      return;
    }
    var geometry = resources.getGeometryAllocator();
    var indices = resources.getIndexAllocator();
    var geometryBatch = geometry.getBackingArena() instanceof SodiumArenaBatch batch ? batch : null;
    var indexBatch = indices.getBackingArena() instanceof SodiumArenaBatch batch ? batch : null;
    if (geometryBatch != null) geometryBatch.portalix$beginRelease(geometry);
    try {
      if (indexBatch != null) indexBatch.portalix$beginRelease(indices);
      try {
        release.run();
      } finally {
        if (indexBatch != null) indexBatch.portalix$endRelease();
      }
    } finally {
      if (geometryBatch != null) geometryBatch.portalix$endRelease();
    }
  }

  @Inject(method = "onIndexSegmentChange", at = @At("HEAD"), cancellable = true)
  private void portalix$relocated(int ownerIndex, CallbackInfo ci) {
    if (ownerIndex != SodiumPortalIndices.OWNER) return;
    ((RenderRegion) (Object) this).clearCachedBatchFor(DefaultTerrainRenderPasses.TRANSLUCENT);
    ci.cancel();
  }
}
