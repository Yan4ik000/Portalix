package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.LivingEntityAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class EntityMovementAccess {
  private EntityMovementAccess() {}

  static void replayMove(Entity entity, MoverType mover, Vec3 movement) {
    // A client-controlled vehicle cannot simulate its own travel on the server.
    var nativeMover = mover == MoverType.SELF && !entity.canSimulateMovement() ? MoverType.PLAYER : mover;
    entity.move(nativeMover, movement);
  }

  static void syncVelocity(Entity entity) {
    entity.syncVelocity = true;
  }

  static float airDrag(Player player) {
    return ((LivingEntityAccessor) player).portalix$airDrag();
  }

  static void prepareTracking(Entity entity) {
    entity.syncPosition = true;
    entity.needsSync = true;
    entity.getInterpolation().interpolationTracker().clear();
  }

  static void cancelInterpolation(Entity entity) {
    entity.getInterpolation().cancel();
  }
}
