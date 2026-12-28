package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import dev.portalix.client.portal.terrain.TerrainStagingCapacityAccess;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionRenderDispatcher.class)
abstract class TerrainStagingAllocationMixin {
  @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/vertex/StagingBuffer;create(Ljava/lang/String;Lcom/mojang/renderpearl/api/device/GpuDevice;I)Lcom/mojang/blaze3d/vertex/StagingBuffer;"))
  private StagingBuffer portalix$terrainBuffer(
      String name, GpuDevice device, int size, Operation<StagingBuffer> original) {
    return TerrainStagingCapacityAccess.allocate(() -> original.call(name, device, size));
  }
}
