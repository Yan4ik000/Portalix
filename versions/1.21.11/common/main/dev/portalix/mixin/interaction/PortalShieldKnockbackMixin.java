package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class PortalShieldKnockbackMixin {
  @WrapOperation(
      method = "applyItemBlocking*", require = 1, allow = 1,
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/entity/LivingEntity;blockUsingItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
  private void portalix$carryShieldFrame(LivingEntity defender, ServerLevel level,
      LivingEntity attacker, Operation<Void> original, @Local(argsOnly = true) DamageSource source) {
    PortalAttackDamageSource.block(attacker, defender, source, () -> original.call(defender, level, attacker));
  }

  @ModifyExpressionValue(method = "blockedByItem", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getX()D", ordinal = 1))
  private double portalix$shieldX(double x, @Local(argsOnly = true) LivingEntity defender) {
    var origin = PortalAttackDamageSource.shieldOrigin((LivingEntity) (Object) this, defender);
    return origin == null ? x : origin.x;
  }

  @ModifyExpressionValue(method = "blockedByItem", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D", ordinal = 1))
  private double portalix$shieldZ(double z, @Local(argsOnly = true) LivingEntity defender) {
    var origin = PortalAttackDamageSource.shieldOrigin((LivingEntity) (Object) this, defender);
    return origin == null ? z : origin.z;
  }
}
