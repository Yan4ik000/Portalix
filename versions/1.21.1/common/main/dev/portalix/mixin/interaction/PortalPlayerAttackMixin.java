package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.query.PortalAttackDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PortalPlayerAttackMixin {
  @ModifyExpressionValue(method = "attack", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/damagesource/DamageSources;playerAttack(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/damagesource/DamageSource;"))
  private DamageSource portalix$attackFrame(DamageSource original, Entity target) {
    var player = (Player) (Object) this;
    return PortalAttackDamageSource.throughPortal(player, target, player.getMainHandItem(), original);
  }

  @ModifyExpressionValue(method = "attack", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/player/Player;getYRot()F"))
  private float portalix$attackYaw(float yaw, @Local DamageSource source) {
    return source instanceof PortalAttackDamageSource portal ? portal.yaw() : yaw;
  }

  @WrapOperation(method = "attack", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/player/Player;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"))
  private double portalix$sweepDistance(Player player, Entity target, Operation<Double> original,
      @Local DamageSource source) {
    return source instanceof PortalAttackDamageSource portal
        ? portal.distanceToSqr(target) : original.call(player, target);
  }
}
