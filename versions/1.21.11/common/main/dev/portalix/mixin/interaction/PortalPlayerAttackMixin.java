package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Player.class)
abstract class PortalPlayerAttackMixin {
  @WrapOperation(
      method = {"attack", "stabAttack"},
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;createAttackSource(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/damagesource/DamageSource;"),
      require = 2,
      allow = 2)
  private DamageSource portalix$attackFrame(
      Player player, ItemStack weapon, Operation<DamageSource> original,
      @Local(argsOnly = true) Entity target) {
    return PortalAttackDamageSource.throughPortal(player, target, weapon, original.call(player, weapon));
  }

  @ModifyExpressionValue(method = "doSweepAttack*",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getYRot()F"),
      slice = @Slice(
          from = @At(value = "INVOKE", target =
              "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
          to = @At(value = "INVOKE", target =
              "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;doPostAttackEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V")),
      require = 2, allow = 2)
  private float portalix$sweepYaw(float yaw, @Local(argsOnly = true) DamageSource source) {
    return source instanceof PortalAttackDamageSource portal ? portal.yaw() : yaw;
  }

  @WrapOperation(method = "doSweepAttack*",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"),
      require = 1,
      allow = 1)
  private double portalix$sweepDistance(
      Player player, Entity target, Operation<Double> original,
      @Local(argsOnly = true) DamageSource source) {
    return source instanceof PortalAttackDamageSource portal
        ? portal.distanceToSqr(target)
        : original.call(player, target);
  }
}
