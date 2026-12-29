package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityCollisionAccessor;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class MovementEffects {
  private MovementEffects() {}

  static void piston(EntityCollisionAccessor access, List<Entity.Movement> movements) {
    // The native two-position overload accumulates fall distance along the supplied movements.
    access.portalix$applyMovementEffects(movements, true);
  }

  static void checkFallDamage(Entity subject, Vec3 movement) {
    subject.updateFallDistanceAndCheckFallDamageForClientControlledEntity(movement, subject.onGround());
  }
}
