package dev.portalix.client.mixin.oit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.portalix.client.portal.render.OitRefractionPass;
import dev.portalix.client.portal.render.PortalLevelDraws;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(OitRenderPassProvider.class)
abstract class OitAccumulatePassMixin {
  @WrapOperation(method = "createAccumulatePass", at = @At(value = "INVOKE",
      target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;"), allow = 1)
  private static RenderPass portalix$captureLayers(
      CommandEncoder encoder, RenderPassDescriptor descriptor, Operation<RenderPass> original) {
    var layers = PortalLevelDraws.refractionLayers();
    if (layers == null || !layers.complete()) return original.call(encoder, descriptor);
    var pass = original.call(encoder, layers.accumulate(descriptor));
    ((OitRefractionPass) pass).portalix$capture(layers);
    pass.setUniform("PortalWaveDepth", layers.waveDepth(),
        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    return pass;
  }
}
