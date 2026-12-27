package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class PortalShieldKnockbackMixin {
  // Paper defers blocking until the damage event in actuallyHurt has been accepted.
  @WrapOperation(
      method = {"hurt", "actuallyHurt"}, require = 1, allow = 1,
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/entity/LivingEntity;blockUsingShield(Lnet/minecraft/world/entity/LivingEntity;)V"))
  private void portalix$carryShieldFrame(LivingEntity defender,
      LivingEntity attacker, Operation<Void> original, @Local(argsOnly = true) DamageSource source) {
    PortalAttackDamageSource.block(attacker, defender, source, () -> original.call(defender, attacker));
  }

  @ModifyExpressionValue(method = "blockedByShield", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getX()D", ordinal = 1))
  private double portalix$shieldX(double x, @Local(argsOnly = true) LivingEntity defender) {
    var origin = PortalAttackDamageSource.shieldOrigin((LivingEntity) (Object) this, defender);
    return origin == null ? x : origin.x;
  }

  @ModifyExpressionValue(method = "blockedByShield", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D", ordinal = 1))
  private double portalix$shieldZ(double z, @Local(argsOnly = true) LivingEntity defender) {
    var origin = PortalAttackDamageSource.shieldOrigin((LivingEntity) (Object) this, defender);
    return origin == null ? z : origin.z;
  }
}
