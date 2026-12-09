package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileUtil.class)
abstract class PortalProjectileHitboxMixin {
  private static final String PICK_HIT =
      "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";
  private static final String PROJECTILE_HIT =
      "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;";
  private static final String PROJECTILE_HITS =
      "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;ZZ)Ljava/util/Collection;";

  @WrapOperation(
      method = {PICK_HIT, PROJECTILE_HIT, PROJECTILE_HITS},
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

  @WrapMethod(method = PICK_HIT, require = 1, allow = 1)
  private static EntityHitResult portalix$pickHit(Entity source, Vec3 from, Vec3 to, AABB bounds,
      Predicate<Entity> matching, double reachSquared, Operation<EntityHitResult> original) {
    return PortalPassagePose.queryInteractionBounds(
        bounds, () -> original.call(source, from, to, bounds, matching, reachSquared));
  }

  @WrapMethod(method = PROJECTILE_HIT, require = 1, allow = 1)
  private static EntityHitResult portalix$projectileHit(Level level, Entity source, Vec3 from, Vec3 to,
      AABB bounds, Predicate<Entity> matching, float margin, Operation<EntityHitResult> original) {
    return PortalPassagePose.queryInteractionBounds(
        bounds, () -> original.call(level, source, from, to, bounds, matching, margin));
  }

  @WrapMethod(method = PROJECTILE_HITS, require = 1, allow = 1)
  private static Collection<EntityHitResult> portalix$projectileHits(Level level, Entity source,
      Vec3 from, Vec3 to, AABB bounds, Predicate<Entity> matching, float margin,
      ClipContext.Block clipType, boolean includeFromEntity, boolean projectSurfaceHitLocation,
      Operation<Collection<EntityHitResult>> original) {
    boolean includeArrival = ProjectilePortalMovement.consumeArrowArrival(source) || includeFromEntity;
    return PortalPassagePose.queryInteractionBounds(bounds, () -> original.call(
        level, source, from, to, bounds, matching, margin, clipType, includeArrival, projectSurfaceHitLocation));
  }
}
