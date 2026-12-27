package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityCollisionAccessor;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class MovementEffects {
  private MovementEffects() {}

  static void piston(EntityCollisionAccessor access, List<Entity.Movement> movements) {
    access.portalix$applyMovementEffects(movements);
  }

  static void checkFallDamage(Entity subject, Vec3 movement) {
    subject.doCheckFallDamage(movement.x, movement.y, movement.z, subject.onGround());
  }
}
