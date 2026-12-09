package dev.portalix.client.mixin.compat.sodium.v090;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import java.util.ArrayList;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UniformBufferManager.class, remap = false)
abstract class SodiumViewUniformsMixin {
  @Unique private final List<MappableRingBuffer> portalix$extraBuffers = new ArrayList<>();
  @Unique private long portalix$frame = Long.MIN_VALUE;
  @Unique private int portalix$slot;

  @WrapOperation(method = "update", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/MappableRingBuffer;rotate()V"))
  private void portalix$nextBuffer(MappableRingBuffer primary, Operation<Void> rotate) {
    long frame = PortalFrameTerrainBudget.frame();
    portalix$slot = frame == portalix$frame ? portalix$slot + 1 : 0;
    portalix$frame = frame;
    if (portalix$slot > portalix$extraBuffers.size()) {
      var prototype = primary.currentBuffer();
      portalix$extraBuffers.add(new MappableRingBuffer(() -> "Portal terrain uniforms", prototype.usage(), Math.toIntExact(prototype.size())));
    }
    rotate.call(portalix$slot == 0 ? primary : portalix$extraBuffers.get(portalix$slot - 1));
  }

  @WrapOperation(method = {"update", "getUniformBuffer"}, at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/MappableRingBuffer;currentBuffer()Lcom/mojang/blaze3d/buffers/GpuBuffer;"))
  private GpuBuffer portalix$currentBuffer(MappableRingBuffer primary, Operation<GpuBuffer> current) {
    return current.call(portalix$slot == 0 ? primary : portalix$extraBuffers.get(portalix$slot - 1));
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$releaseBuffers(CallbackInfo ci) {
    portalix$extraBuffers.forEach(MappableRingBuffer::close);
  }
}
