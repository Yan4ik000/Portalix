package dev.portalix.client.mixin.compat.iris.nativebackend;

import dev.portalix.client.compat.iris.IrisSampledImage;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.irisshaders.iris.samplers.VulkanHeapLayout;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap.DescriptorWrite;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap.ImageSampler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanSamplerHeap.Frame.class)
abstract class IrisVulkanDescriptorFrameMixin {
  @Shadow @Final private Long2ObjectMap<DescriptorWrite> written;
  @Unique private final Int2ObjectOpenHashMap<Object> portalix$imageOwners = new Int2ObjectOpenHashMap<>();

  @Inject(method = "writeImage", at = @At("HEAD"))
  private void portalix$checkImageLifetime(int index, ImageSampler sampled, CallbackInfo ci) {
    Object owner = ((IrisSampledImage) (Object) sampled).portalix$imageOwner();
    if (portalix$imageOwners.put(index, owner) == owner) return;
    long slot = (long) VulkanHeapLayout.IMAGES_BINDING << 32 | Integer.toUnsignedLong(index);
    var cached = written.get(slot);
    // A replacement image view can reuse the handle of a destroyed view.
    if (cached != null && cached.view() == sampled.imageView()) written.remove(slot);
  }
}
