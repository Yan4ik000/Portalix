package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.compat.java.ScopedValue;
import dev.portalix.portal.query.PortalAttackDamageSource;
import dev.portalix.portal.query.PortalAttackDamageSource.Knockback;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PortalAttackKnockbackMixin {
  @Unique private static final ScopedValue<Knockback> portalix$knockback = ScopedValue.newInstance();

  @WrapOperation(
      method = {"attack", "stabAttack"},
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/entity/player/Player;causeExtraKnockback(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V"),
      require = 2,
      allow = 2)
  private void portalix$carryAttackFrame(Player player, Entity target, float strength,
      Vec3 movement, Operation<Void> original, @Local(ordinal = 0) DamageSource source) {
    ScopedValue.where(portalix$knockback, new Knockback(player, target, source))
        .run(() -> original.call(player, target, strength, movement));
  }

  @WrapOperation(
      method = "causeExtraKnockback",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getYRot()F"))
  private float portalix$attackYaw(
      Player player, Operation<Float> original, @Local(argsOnly = true) Entity target) {
    var attack = portalix$knockback.orElse(null);
    var portal = attack == null ? null : attack.portalSource(player, target);
    return portal == null ? original.call(player) : portal.yaw();
  }
}
