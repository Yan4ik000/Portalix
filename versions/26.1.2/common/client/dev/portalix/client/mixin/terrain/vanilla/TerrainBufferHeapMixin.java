package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.GraphicsWorkarounds;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.vertex.TlsfAllocator;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import com.mojang.datafixers.util.Pair;
import dev.portalix.client.portal.terrain.TerrainBufferSizing;
import dev.portalix.client.portal.terrain.TerrainStagedAllocationAccess;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UberGpuBuffer.class)
abstract class TerrainBufferHeapMixin {
  @Shadow @Final private int alignSize;
  @Shadow @Final private List<Pair<TlsfAllocator, UberGpuBuffer.UberGpuBufferHeap>> nodes;
  @Shadow @Final private Object2ObjectOpenHashMap<?, ?> stagedAllocations;
  @Shadow @Final private Map<?, TlsfAllocator.Allocation> allocationMap;
  @Unique private int portalix$maximumHeapSize;

  @Inject(method = "<init>", at = @At("RETURN"))
  private void portalix$captureHeapSize(String name, int usage, int heapSize, int alignment,
      GpuDevice device, int stagingSize, GraphicsWorkarounds workarounds, CallbackInfo ci) {
    portalix$maximumHeapSize = heapSize;
  }

  @ModifyExpressionValue(method = "uploadStagedAllocations", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/buffers/GpuBuffer;size()J"), allow = 1)
  private long portalix$configuredHeapSize(long firstHeapSize) {
    return portalix$maximumHeapSize;
  }

  @WrapOperation(
      method = "uploadStagedAllocations",
      at = @At(value = "NEW", target = "com/mojang/blaze3d/vertex/UberGpuBuffer$UberGpuBufferHeap"))
  private UberGpuBuffer.UberGpuBufferHeap portalix$heapForBatch(
      long maximum,
      GpuDevice device,
      int usage,
      String name,
      Operation<UberGpuBuffer.UberGpuBufferHeap> original) {

    long pending = 256;
    for (var entry : stagedAllocations.values()) {
      long size = ((TerrainStagedAllocationAccess) entry).portalix$size();
      pending += TerrainBufferSizing.allocationSize(size, alignSize);
    }
    // This version always keeps one heap and starts it at full size. Grow only
    // with the meshes that have already spilled into additional heaps.
    var base = nodes.getFirst().getSecond();
    long overflow = 0;
    for (var allocation : allocationMap.values()) {
      if (allocation.getHeap() != base) overflow += allocation.getSize();
    }
    long size = TerrainBufferSizing.nextHeap(maximum, overflow, pending);
    return original.call(size, device, usage, name);
  }
}
