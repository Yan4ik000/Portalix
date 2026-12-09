package dev.portalix.compat.minecraft;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class EntityMovementAccess {
  private EntityMovementAccess() {}

  static void replayMove(Entity entity, MoverType mover, Vec3 movement) {
    entity.move(mover, movement);
  }

  static void syncVelocity(Entity entity) {
    entity.hurtMarked = true;
  }

  static float airDrag(Player player) {
    return 0.98F;
  }

  static void prepareTracking(Entity entity) {
    entity.needsSync = true;
  }

  static void cancelInterpolation(Entity entity) {
    var interpolation = entity.getInterpolation();
    if (interpolation != null) interpolation.cancel();
  }
}
