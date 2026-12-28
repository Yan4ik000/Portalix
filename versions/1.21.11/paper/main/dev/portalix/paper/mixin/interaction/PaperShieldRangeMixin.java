package dev.portalix.paper.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class PaperShieldRangeMixin {
  @WrapOperation(method = {"applyItemBlocking*", "blockingItemEffects"}, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"),
      require = 2, allow = 2)
  private double portalix$shieldRange(LivingEntity attacker, Entity defender, Operation<Double> original,
      @Local(argsOnly = true) DamageSource source) {
    return source instanceof PortalAttackDamageSource portal && attacker == source.getDirectEntity()
        ? portal.distanceToSqr(defender) : original.call(attacker, defender);
  }
}
