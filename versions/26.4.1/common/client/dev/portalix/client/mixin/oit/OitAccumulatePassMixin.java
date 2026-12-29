package dev.portalix.client.mixin.oit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPass;
import dev.portalix.client.portal.render.PortalLevelDraws;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class OitAccumulatePassMixin {
  @WrapOperation(method = "executeOit", at = @At(value = "INVOKE",
      target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;"), allow = 1)
  private RenderPass portalix$captureLayers(
      CommandEncoder encoder, RenderPassDescriptor descriptor, Operation<RenderPass> original) {
    var layers = PortalLevelDraws.refractionLayers();
    var pass = original.call(encoder, OitRefractionLayers.store(descriptor, layers));
    if (layers != null) ((OitRefractionPass) pass).portalix$capture(layers);
    return pass;
  }
}
