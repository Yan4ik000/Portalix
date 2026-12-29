package dev.portalix.client.mixin.compat.iris.nativebackend;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(VulkanSamplerHeap.Frame.class)
public interface IrisVulkanFrameAccessor {
  @Accessor("written")
  Long2ObjectMap<VulkanSamplerHeap.DescriptorWrite> portalix$written();
}
