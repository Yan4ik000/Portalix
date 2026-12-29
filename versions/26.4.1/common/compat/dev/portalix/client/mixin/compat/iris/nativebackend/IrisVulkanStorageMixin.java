package dev.portalix.client.mixin.compat.iris.nativebackend;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.samplers.VulkanHeapLayout;
import net.irisshaders.iris.vulkan.VulkanPackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IrisRenderingPipeline.class)
abstract class IrisVulkanStorageMixin {
  @ModifyExpressionValue(method = "beginLevelRendering", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/targets/RenderTargets;resizeIfNeeded(ILcom/mojang/renderpearl/api/textures/GpuTexture;IILnet/irisshaders/iris/gl/texture/DepthBufferFormat;Lnet/irisshaders/iris/shaderpack/properties/PackDirectives;)Z"))
  private boolean portalix$resizeStorage(boolean changed) {
    if (!changed) return false;
    var pack = ((IrisRenderingPipeline) (Object) this).getPackSamplers().getResources();
    if (pack instanceof VulkanPackResources vulkan) {
      // Storage images bypass writeImage and have no owner token. A resized portal
      // can reuse a numeric view handle in any of the heap's in-flight descriptor sets.
      var heap = (IrisVulkanHeapAccessor) vulkan.getSamplerHeap();
      for (var frame : heap.portalix$frames())
        ((IrisVulkanFrameAccessor) frame).portalix$written().values()
            .removeIf(write -> write.binding() >= VulkanHeapLayout.STORAGE_IMAGES_BINDING);
    }
    return true;
  }
}
