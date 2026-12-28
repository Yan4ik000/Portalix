package dev.portalix.client.mixin.gpu;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vulkan.VulkanBindGroupLayout;
import com.mojang.blaze3d.vulkan.VulkanRenderPass;
import com.mojang.blaze3d.vulkan.VulkanRenderPipeline;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.VulkanDescriptorChanges;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkWriteDescriptorSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanRenderPass.class)
abstract class VulkanDescriptorBindingsMixin {
  @Shadow protected VulkanRenderPipeline pipeline;
  @Shadow private boolean anyDescriptorDirty;
  @Unique private boolean portalix$fullPush = true;
  @Unique private boolean portalix$trackBindings;
  @Unique private boolean portalix$updating;
  @Unique private boolean portalix$publishingAll;
  @Unique private VulkanRenderPipeline portalix$boundPipeline;
  @Unique private VulkanDescriptorChanges<VulkanBindGroupLayout.Entry> portalix$changes;
  @Unique private List<VulkanBindGroupLayout.Entry> portalix$entries;

  @Inject(method = "setPipeline", at = @At("HEAD"))
  private void portalix$pipelineChanged(RenderPipeline source, CallbackInfo ci) {
    // Opaque terrain changes the section uniform on every draw. Use the same path in both cameras.
    portalix$trackBindings = PortalSceneManager.isPortalView()
        || (source == RenderPipelines.SOLID_TERRAIN || source == RenderPipelines.CUTOUT_TERRAIN)
            && !IrisShaders.active();
    portalix$fullPush = true;
  }

  @Inject(method = "bindTexture", at = @At("RETURN"), allow = 2)
  private void portalix$textureChanged(
      String name, GpuTextureView texture, GpuSampler sampler, CallbackInfo ci) {
    portalix$markBinding(name);
  }

  @Inject(method = "setUniform(Ljava/lang/String;Lcom/mojang/blaze3d/buffers/GpuBuffer;)V",
      at = @At("RETURN"), allow = 1)
  private void portalix$uniformChanged(String name, GpuBuffer value, CallbackInfo ci) {
    portalix$markBinding(name);
  }

  @Inject(method = "setUniform(Ljava/lang/String;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
      at = @At("RETURN"), allow = 1)
  private void portalix$uniformSliceChanged(String name, GpuBufferSlice value, CallbackInfo ci) {
    portalix$markBinding(name);
  }

  @Unique
  private void portalix$markBinding(String name) {
    anyDescriptorDirty = true;
    if (portalix$fullPush || pipeline != portalix$boundPipeline) return;
    var entries = pipeline.layout().entries();
    for (int i = 0; i < entries.size(); i++) {
      if (entries.get(i).name().equals(name)) {
        if (portalix$changes == null) portalix$changes = new VulkanDescriptorChanges<>(entries.size());
        portalix$changes.mark(i);
      }
    }
  }

  @Inject(method = "pushDescriptors", at = @At("HEAD"))
  private void portalix$selectBindings(CallbackInfo ci) {
    portalix$updating = anyDescriptorDirty && portalix$trackBindings;
    if (!portalix$updating) {
      portalix$fullPush = true;
      portalix$publishingAll = true;
      return;
    }
    var entries = pipeline.layout().entries();
    portalix$publishingAll = portalix$fullPush || pipeline != portalix$boundPipeline;
    if (portalix$publishingAll) {
      portalix$entries = entries;
    } else {
      portalix$entries = portalix$changes == null ? List.of() : portalix$changes.select(entries);
    }
  }

  @WrapOperation(
      method = "pushDescriptors",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/mojang/blaze3d/vulkan/VulkanBindGroupLayout;entries()Ljava/util/List;"))
  private List<VulkanBindGroupLayout.Entry> portalix$changedEntries(
      VulkanBindGroupLayout layout, Operation<List<VulkanBindGroupLayout.Entry>> original) {
    return portalix$updating ? portalix$entries : original.call(layout);
  }

  @WrapOperation(
      method = "pushDescriptors",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lorg/lwjgl/vulkan/VkWriteDescriptorSet;dstBinding(I)Lorg/lwjgl/vulkan/VkWriteDescriptorSet;"))
  private VkWriteDescriptorSet portalix$bindingNumber(
      VkWriteDescriptorSet write, int index, Operation<VkWriteDescriptorSet> original) {
    return original.call(write, portalix$publishingAll ? index : portalix$changes.binding(index));
  }

  @WrapOperation(
      method = "pushDescriptors",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lorg/lwjgl/vulkan/KHRPushDescriptor;vkCmdPushDescriptorSetKHR(Lorg/lwjgl/vulkan/VkCommandBuffer;IJILorg/lwjgl/vulkan/VkWriteDescriptorSet$Buffer;)V"))
  private void portalix$pushChanges(
      VkCommandBuffer commands,
      int bindPoint,
      long layout,
      int set,
      VkWriteDescriptorSet.Buffer writes,
      Operation<Void> original) {
    if (writes.hasRemaining()) original.call(commands, bindPoint, layout, set, writes);
  }

  @Inject(method = "pushDescriptors", at = @At("RETURN"))
  private void portalix$publishedBindings(CallbackInfo ci) {
    if (!portalix$updating) return;
    if (portalix$changes != null) portalix$changes.clear();
    portalix$boundPipeline = pipeline;
    portalix$fullPush = false;
  }
}
