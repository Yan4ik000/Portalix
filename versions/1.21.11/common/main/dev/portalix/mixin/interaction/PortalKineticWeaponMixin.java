package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.datafixers.util.Either;
import dev.portalix.portal.query.PortalWeaponTrace;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(KineticWeapon.class)
abstract class PortalKineticWeaponMixin {
  @WrapOperation(method = "damageEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitEntitiesAlong(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/component/AttackRange;Ljava/util/function/Predicate;Lnet/minecraft/world/level/ClipContext$Block;)Lcom/mojang/datafixers/util/Either;"),
      require = 1, allow = 1)
  private Either<BlockHitResult, Collection<EntityHitResult>> portalix$trace(
      Entity attacker, AttackRange range, Predicate<Entity> matching, ClipContext.Block blocks,
      Operation<Either<BlockHitResult, Collection<EntityHitResult>>> original,
      @Share("weaponTrace") LocalRef<PortalWeaponTrace> trace) {
    var routed = PortalWeaponTrace.cast(attacker, range, matching, blocks);
    trace.set(routed);
    return routed == null ? original.call(attacker, range, matching, blocks) : routed.targets();
  }

  @WrapOperation(method = "damageEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/item/component/KineticWeapon;getMotion(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"),
      slice = @Slice(from = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/entity/LivingEntity;rememberStabbedEntity(Lnet/minecraft/world/entity/Entity;)V")),
      require = 1, allow = 1)
  private Vec3 portalix$targetMotion(Entity target, Operation<Vec3> original,
      @Local EntityHitResult hit, @Share("weaponTrace") LocalRef<PortalWeaponTrace> trace) {
    var motion = original.call(target);
    var routed = trace.get();
    return routed == null ? motion : routed.targetMotion(hit, motion);
  }

  @WrapOperation(method = "damageEntities", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/LivingEntity;stabAttack(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z"),
      require = 1, allow = 1)
  private boolean portalix$stab(LivingEntity attacker, EquipmentSlot slot, Entity target, float damage,
      boolean dealsDamage, boolean knockback, boolean dismount, Operation<Boolean> original,
      @Local EntityHitResult hit, @Share("weaponTrace") LocalRef<PortalWeaponTrace> trace) {
    return PortalWeaponTrace.stab(trace.get(), hit, attacker, target,
        () -> original.call(attacker, slot, target, damage, dealsDamage, knockback, dismount));
  }
}
