package dev.portalix.client.mixin.compat.iris.nativebackend;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.iris.IrisSampledImage;
import net.irisshaders.iris.gl.sampler.SamplerHolder.TextureBinding;
import net.irisshaders.iris.vulkan.VulkanPackResources;
import net.irisshaders.iris.vulkan.VulkanSamplerHeap.ImageSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanPackResources.class)
abstract class IrisVulkanPackResourcesMixin {
  @ModifyReturnValue(method = "resolve(Lnet/irisshaders/iris/gl/sampler/SamplerHolder$TextureBinding$Resolved;)Lnet/irisshaders/iris/vulkan/VulkanSamplerHeap$ImageSampler;", at = @At("RETURN"))
  private ImageSampler portalix$rememberImageOwner(ImageSampler sampled, TextureBinding.Resolved binding) {
    ((IrisSampledImage) (Object) sampled).portalix$imageOwner(
        binding.image() == null ? binding.texture() : binding.image());
    return sampled;
  }
}
