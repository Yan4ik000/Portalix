package dev.portalix.client.mixin.compat.iris.nativebackend;

import dev.portalix.client.compat.iris.IrisSampledImage;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VulkanSamplerHeap.ImageSampler.class)
abstract class IrisSampledImageMixin implements IrisSampledImage {
  @Unique private Object portalix$imageOwner;

  @Override
  public Object portalix$imageOwner() { return portalix$imageOwner; }

  @Override
  public void portalix$imageOwner(Object owner) { portalix$imageOwner = owner; }
}
