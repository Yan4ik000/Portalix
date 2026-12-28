package dev.portalix.client.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(InventoryScreen.class)
abstract class PortalInventoryMixin {
  // NeoForge moves the preview translation into the angle overload.
  @ModifyExpressionValue(
      method = {"renderEntityInInventoryFollowsMouse", "renderEntityInInventoryFollowsAngle"},
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getBbHeight()F"),
      require = 1, allow = 1)
  private static float portalix$previewHeight(float height, @Local(argsOnly = true) LivingEntity entity) {
    return PortalPassagePose.compact(entity)
        ? PortalPassagePose.interactionDimensions(entity).height() : height;
  }
}
