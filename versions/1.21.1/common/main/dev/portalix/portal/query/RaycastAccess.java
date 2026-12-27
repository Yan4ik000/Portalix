package dev.portalix.portal.query;

import dev.portalix.portal.traversal.PortalPassagePose;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class RaycastAccess {
  private RaycastAccess() {}

  static BlockHitResult blocks(Level level, ClipContext context) {
    return level.clip(context);
  }

  static boolean worldBorder(BlockHitResult hit) {
    return false;
  }

  static float projectileMargin(Entity source) {
    return 0.3F;
  }

  static HitResult projectileExit(Entity source, Vec3 start, Vec3 end, Predicate<Entity> entities,
      ClipContext.Block blocks, float margin) {
    return PortalRaycast.clip(source, start, end, entities, blocks, ClipContext.Fluid.NONE, margin);
  }

  static EntityHitResult contact(Entity source, Vec3 start, Vec3 limit, float margin, EntityHitResult entityHit) {
    // The 1.21.1 overload returns the selected entity's feet. Compare the portal plane
    // with the actual contact on the inflated hitbox used by the native query.
    var target = entityHit.getEntity();
    var box = PortalPassagePose.interactionBounds(target).inflate(margin);
    if (PortalRaycast.atProjectileExit(source) && box.contains(start)) return new EntityHitResult(target, start);
    return box.clip(start, limit).map(point -> new EntityHitResult(target, point)).orElse(entityHit);
  }
}
