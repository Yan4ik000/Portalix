package dev.portalix.client.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.PortalixClient;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntityRenderer.class)
public abstract class HeldItemMixin {
  @ModifyExpressionValue(
      method =
          "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;sin(F)F"))
  private float portalix$bob(float value, @Local(argsOnly = true) ItemEntity entity) {
    return PortalixClient.carryController().owner(entity) != null ? -1.0F : value;
  }

  @ModifyExpressionValue(
      method =
          "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;getSpin(F)F"))
  private float portalix$spin(float value, @Local(argsOnly = true) ItemEntity entity) {
    return PortalixClient.carryController().owner(entity) != null ? (float) (-Math.PI / 2) : value;
  }
}
