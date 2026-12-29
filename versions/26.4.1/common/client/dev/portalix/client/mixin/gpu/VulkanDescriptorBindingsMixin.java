package dev.portalix.client.mixin.gpu;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo.Uniform;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPass;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCopyDescriptorSet;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkWriteDescriptorSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanRenderPass.class)
abstract class VulkanDescriptorBindingsMixin {
  @Unique private long portalix$previousSet;
  @Unique private BitSet portalix$dirty;
  @Unique private List<Uniform> portalix$changed;
  @Unique private List<Uniform> portalix$unchanged;

  @Inject(method = {"setPipeline", "nextSubpass"}, at = @At("HEAD"))
  private void portalix$invalidate(CallbackInfo ci) {
    portalix$previousSet = 0;
  }

  @Inject(method = "setUniform", at = @At("RETURN"))
  private void portalix$changed(int index, Object value, CallbackInfo ci) {
    if (portalix$previousSet != 0) portalix$dirty.set(index);
  }

  @ModifyExpressionValue(method = "pushDescriptors", at = @At(value = "INVOKE",
      target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanRenderPipeline;uniforms()Ljava/util/List;"))
  private List<Uniform> portalix$select(List<Uniform> uniforms) {
    if (portalix$previousSet == 0 || portalix$dirty.isEmpty()) return uniforms;
    if (portalix$changed == null) {
      portalix$changed = new ArrayList<>(uniforms.size());
      portalix$unchanged = new ArrayList<>(uniforms.size());
    }
    portalix$changed.clear();
    portalix$unchanged.clear();
    // Binding numbers are shader locations, not offsets in the list of active uniforms.
    for (var uniform : uniforms) {
      (portalix$dirty.get(uniform.binding()) ? portalix$changed : portalix$unchanged).add(uniform);
    }
    if (!portalix$changed.isEmpty()) return portalix$changed;
    portalix$unchanged.clear();
    return uniforms;
  }

  @WrapOperation(method = "pushDescriptors", at = @At(value = "INVOKE", target =
      "Lorg/lwjgl/vulkan/VK12;vkUpdateDescriptorSets(Lorg/lwjgl/vulkan/VkDevice;Lorg/lwjgl/vulkan/VkWriteDescriptorSet$Buffer;Lorg/lwjgl/vulkan/VkCopyDescriptorSet$Buffer;)V"))
  private void portalix$publish(VkDevice device, VkWriteDescriptorSet.Buffer writes,
      VkCopyDescriptorSet.Buffer copies, Operation<Void> original) {
    if (!writes.hasRemaining()) {
      original.call(device, writes, copies);
      return;
    }
    long next = writes.get(writes.position()).dstSet();
    if (portalix$previousSet != 0 && portalix$unchanged != null && !portalix$unchanged.isEmpty()) {
      // Each draw binds a fresh descriptor set. Reuse the previous descriptors in the same
      // update instead of rebuilding native buffer and image descriptors for every section.
      try (var stack = MemoryStack.stackPush()) {
        int start = copies == null ? 0 : copies.remaining();
        var reused = VkCopyDescriptorSet.calloc(start + portalix$unchanged.size(), stack);
        for (int i = 0; i < start; i++) reused.get(i).set(copies.get(copies.position() + i));
        for (int i = 0; i < portalix$unchanged.size(); i++) {
          int binding = portalix$unchanged.get(i).binding();
          reused.get(start + i).sType$Default().srcSet(portalix$previousSet).srcBinding(binding)
              .dstSet(next).dstBinding(binding).descriptorCount(1);
        }
        original.call(device, writes, reused);
      }
      portalix$unchanged.clear();
    } else {
      original.call(device, writes, copies);
    }
    if (PortalSceneManager.isPortalView()) {
      if (portalix$dirty == null) portalix$dirty = new BitSet();
      else portalix$dirty.clear();
      portalix$previousSet = next;
    } else {
      portalix$previousSet = 0;
    }
  }
}
