package dev.portalix.test.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.portalix.test.client.FrameCapture;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class RegressionWorldProjectionMixin {
  @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), allow = 1)
  private GpuBufferSlice captureWorldProjection(ProjectionMatrixBuffer buffer, Matrix4f projection, Operation<GpuBufferSlice> original) {
    GameRenderer renderer = (GameRenderer) (Object) this;
    var camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
    FrameCapture.worldProjection(projection, camera.viewRotationMatrix, camera.pos, camera.xRot, camera.yRot);
    return original.call(buffer, projection);
  }
}
