package dev.portalix.client.mixin.compat.iris.nativebackend;

import net.irisshaders.iris.vulkan.VulkanSamplerHeap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(VulkanSamplerHeap.class)
public interface IrisVulkanHeapAccessor {
  @Accessor("frames")
  VulkanSamplerHeap.Frame[] portalix$frames();
}
