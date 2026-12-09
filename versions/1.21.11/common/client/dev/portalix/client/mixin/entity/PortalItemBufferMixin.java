package dev.portalix.client.mixin.entity;

import dev.portalix.client.portal.entity.PortalEntityClipping;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ItemRenderer.class)
abstract class PortalItemBufferMixin {
  @ModifyArg(method = {"getFoilBuffer", "getSpecialFoilBuffer"}, at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
      index = 0, require = 7, allow = 7)
  private static RenderType portalix$clipItemBuffer(RenderType type) {
    return PortalEntityClipping.renderType(type);
  }
}
