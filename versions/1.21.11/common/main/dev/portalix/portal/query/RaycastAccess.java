package dev.portalix.portal.query;

import dev.portalix.compat.minecraft.WeaponHitQuery;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class RaycastAccess {
  private RaycastAccess() {}

  static BlockHitResult blocks(Level level, ClipContext context) {
    return level.clipIncludingBorder(context);
  }

  static boolean worldBorder(BlockHitResult hit) {
    return hit.isWorldBorderHit();
  }

  static float projectileMargin(Entity source) {
    return ProjectileUtil.computeMargin(source);
  }

  static HitResult projectileExit(Entity source, Vec3 start, Vec3 end, Predicate<Entity> entities,
      ClipContext.Block blocks, float margin) {
    var block = source.level().clipIncludingBorder(
        new ClipContext(start, end, blocks, ClipContext.Fluid.NONE, source));
    Vec3 limit = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
    HitResult hit = block;
    double nearest = Double.POSITIVE_INFINITY;
    for (var candidate : WeaponHitQuery.entities(source, start, limit, entities, margin, blocks)) {
      double distance = start.distanceToSqr(candidate.getLocation());
      if (distance < nearest) {
        nearest = distance;
        hit = candidate;
      }
    }
    return hit;
  }

  static EntityHitResult contact(Entity source, Vec3 start, Vec3 limit, float margin, EntityHitResult entityHit) {
    return entityHit;
  }
}
