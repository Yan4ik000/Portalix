package dev.portalix.paper.mixin.interaction;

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
abstract class PaperShieldEffectsMixin {
  // Paper applies the effects separately after the damage event.
  @WrapOperation(method = "blockingItemEffects", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/LivingEntity;blockUsingItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
  private void portalix$shieldEffects(LivingEntity defender, ServerLevel level, LivingEntity attacker,
      Operation<Void> original, @Local(argsOnly = true) DamageSource source) {
    PortalAttackDamageSource.block(attacker, defender, source, () -> original.call(defender, level, attacker));
  }
}
