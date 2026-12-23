package dev.portalix.client.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.carry.CarryBindings;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class HeldLivingAnimationMixin {
  @ModifyExpressionValue(
      method =
          "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/WalkAnimationState;speed(F)F"))
  private float portalix$walkSpeed(float value, @Local(argsOnly = true) LivingEntity entity) {
    return CarryBindings.holderId(entity) >= 0 ? 0.0F : value;
  }

  @ModifyExpressionValue(
      method =
          "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/WalkAnimationState;position(F)F"))
  private float portalix$walkPosition(float value, @Local(argsOnly = true) LivingEntity entity) {
    return CarryBindings.holderId(entity) >= 0 ? 0.0F : value;
  }
}
