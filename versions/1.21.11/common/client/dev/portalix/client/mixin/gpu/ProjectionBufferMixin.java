package dev.portalix.client.mixin.gpu;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PerspectiveProjectionMatrixBuffer.class)
abstract class ProjectionBufferMixin {
  @Unique private final Matrix4f portalix$uploadedMatrix = new Matrix4f();
  @Unique private GpuBufferSlice portalix$uploadedSlice;

  @WrapMethod(method = "getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;",
      require = 1, allow = 1)
  private GpuBufferSlice portalix$unchangedProjection(
      Matrix4f matrix, Operation<GpuBufferSlice> original) {
    if (!PortalSceneManager.isPortalView()) {
      portalix$uploadedSlice = null;
      return original.call(matrix);
    }
    if (portalix$uploadedSlice != null && portalix$uploadedMatrix.equals(matrix))
      return portalix$uploadedSlice;
    var slice = original.call(matrix);
    portalix$uploadedMatrix.set(matrix);
    portalix$uploadedSlice = slice;
    return slice;
  }
}
