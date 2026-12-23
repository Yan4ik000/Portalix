package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.portalix.client.portal.terrain.PortalSortSpace;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SectionRenderDispatcher.class)
abstract class TerrainSortUploadMixin {
  @ModifyArg(method = "runTask", index = 0, at = @At(value = "INVOKE", remap = false, target =
      "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
  private Supplier<?> portalix$sortEye(Supplier<?> build) {
    return PortalSortSpace.capture(build);
  }

  @WrapOperation(method = "uploadSectionLayer", at = @At(value = "INVOKE", remap = false, target =
      "Ljava/util/concurrent/CompletableFuture;runAsync(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
  private CompletableFuture<Void> portalix$mesh(Runnable upload, Executor executor,
      Operation<CompletableFuture<Void>> original, @Local(argsOnly = true) VertexBuffer target) {
    return original.call(PortalSortSpace.publish(upload, target, null), executor);
  }

  @WrapOperation(method = "uploadSectionIndexBuffer", at = @At(value = "INVOKE", remap = false, target =
      "Ljava/util/concurrent/CompletableFuture;runAsync(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
  private CompletableFuture<Void> portalix$sort(Runnable upload, Executor executor,
      Operation<CompletableFuture<Void>> original, @Local(argsOnly = true) VertexBuffer target,
      @Local(argsOnly = true) ByteBufferBuilder.Result indices) {
    return original.call(PortalSortSpace.publish(upload, target, indices), executor);
  }
}
