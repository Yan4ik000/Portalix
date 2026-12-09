package dev.portalix.test.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.portalix.test.client.FrameCapture;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class RegressionWorldProjectionMixin {
  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
  private void captureWorldProjection(LevelRenderer level, GraphicsResourceAllocator allocator, DeltaTracker delta,
      boolean blockOutline, Camera camera, Matrix4f view, Matrix4f projection, Matrix4f cullingProjection,
      GpuBufferSlice fog, Vector4f fogColor, boolean renderSky, Operation<Void> original) {
    FrameCapture.worldProjection(projection, view, camera.position(), camera.xRot(), camera.yRot());
    original.call(level, allocator, delta, blockOutline, camera, view, projection, cullingProjection, fog, fogColor, renderSky);
  }
}
