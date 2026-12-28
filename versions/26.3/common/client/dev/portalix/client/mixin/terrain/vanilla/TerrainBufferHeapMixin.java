package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.TlsfAllocator;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.terrain.TerrainBufferSizing;
import dev.portalix.client.portal.terrain.TerrainStagedAllocationAccess;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(UberGpuBuffer.class)
abstract class TerrainBufferHeapMixin {
  @Shadow @Final private int alignSize;
  @Shadow @Final private Object2ObjectOpenHashMap<?, ?> stagedAllocations;
  @Shadow @Final private Map<?, TlsfAllocator.Allocation> allocationMap;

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
      long size = ((TerrainStagedAllocationAccess) entry).portalix$buffer().size();
      pending += TerrainBufferSizing.allocationSize(size, alignSize);
    }
    long live = 0;
    for (var allocation : allocationMap.values()) live += allocation.getSize();
    long size = TerrainBufferSizing.nextHeap(maximum, live, pending);
    // Let Vulkan reserve room for remote sections with the first terrain upload.
    // Growing the device memory pool later can block the render thread for a full frame.
    if (allocationMap.isEmpty() && (usage & GpuBuffer.USAGE_VERTEX) != 0 && !MinecraftRenderAccess.openGl()) {
      size = Math.max(size, maximum / 4);
    }
    return original.call(size, device, usage, name);
  }
}
