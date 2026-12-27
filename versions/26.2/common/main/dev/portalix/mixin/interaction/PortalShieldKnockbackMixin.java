package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class PortalShieldKnockbackMixin {
  @ModifyExpressionValue(method = "blockedByItem", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getX()D", ordinal = 1))
  private double portalix$shieldX(double x, @Local(argsOnly = true) DamageSource source) {
    return source instanceof PortalAttackDamageSource portal ? portal.getSourcePosition().x : x;
  }

  @ModifyExpressionValue(method = "blockedByItem", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D", ordinal = 1))
  private double portalix$shieldZ(double z, @Local(argsOnly = true) DamageSource source) {
    return source instanceof PortalAttackDamageSource portal ? portal.getSourcePosition().z : z;
  }
}
