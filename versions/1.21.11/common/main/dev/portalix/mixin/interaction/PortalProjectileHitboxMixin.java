package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.platform.ModPresence;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Wrap the default-priority projectile candidate filters before they discard carryable items.
@Mixin(value = ProjectileUtil.class, priority = 1100)
abstract class PortalProjectileHitboxMixin {
  @Unique private static final boolean portalix$legacyProjectileFilter =
      ModPresence.INSTANCE.isLoaded("lithium") && ProjectileUtil.class.getClassLoader().getResource(
          "net/caffeinemc/mods/lithium/common/entity/projectile/ProjectileEntityClassGroup.class") != null;

  @WrapOperation(
      method = {
        "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
        "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
        "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;"
      },
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"),
      require = 4,
      allow = 4)
  private static AABB portalix$targetBounds(Entity entity, Operation<AABB> original) {
    return PortalPassagePose.interactionBounds(entity, original.call(entity));
  }

  @WrapOperation(
      method = {
        "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
        "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;"
      },
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
      require = 2, allow = 2)
  private static List<Entity> portalix$findTargets(Level level, Entity source, AABB bounds,
      Predicate<Entity> matching, Operation<List<Entity>> original) {
    return PortalPassagePose.queryInteractionBounds(bounds, () -> original.call(level, source, bounds, matching));
  }

  @WrapOperation(
      method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
      require = 1, allow = 1)
  private static List<Entity> portalix$projectileTargets(Level level, Entity source, AABB bounds,
      Predicate<Entity> matching, Operation<List<Entity>> original) {
    // The old Lithium index excludes carryable items and the visible part of a compact
    // player. Keep the level's normal exclusion rules, including multipart entities.
    if (portalix$legacyProjectileFilter && source != null)
      return PortalPassagePose.queryInteractionBounds(bounds, () -> level.getEntities(source, bounds, matching));
    return PortalPassagePose.queryInteractionBounds(bounds, () -> original.call(level, source, bounds, matching));
  }

  @ModifyVariable(method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;",
      at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1, allow = 1)
  private static boolean portalix$includeArrival(boolean include, @Local(argsOnly = true) Entity source) {
    return ProjectilePortalMovement.consumeArrowArrival(source) || include;
  }
}
