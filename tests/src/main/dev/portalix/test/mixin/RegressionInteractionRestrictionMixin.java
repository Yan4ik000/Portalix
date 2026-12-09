package dev.portalix.test.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.test.CombatRegression;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class RegressionInteractionRestrictionMixin {
  @ModifyExpressionValue(method = "isWithinBlockInteractionRange", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/player/Player;blockInteractionRange()D"))
  private double portalix$blockRange(double ordinary) {
    return CombatRegression.restrictInteraction() ? .125 : ordinary;
  }

  @ModifyExpressionValue(method = "isWithinEntityInteractionRange(Lnet/minecraft/world/phys/AABB;D)Z",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;entityInteractionRange()D"))
  private double portalix$entityRange(double ordinary) {
    return CombatRegression.restrictInteraction() ? .125 : ordinary;
  }

  @ModifyExpressionValue(method = "isWithinAttackRange", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/item/component/AttackRange;isInRange(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;D)Z"))
  private boolean portalix$allowAttack(boolean allowed) {
    return allowed && !CombatRegression.restrictInteraction();
  }
}
