package dev.portalix.portal.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class FloorProtection {
  private static final int RADIUS = 2;

  private FloorProtection() {}

  public static boolean blocks(ServerLevel level, ServerPlayer shooter, BlockPos support, Direction face) {
    if (face != Direction.UP) return false;
    for (var player : level.players()) {
      if (player == shooter || !player.isAlive() || player.isSpectator()) continue;
      var feet = player.blockPosition();
      if (player.onGround() && player.getOnPos().equals(support)) return true;
      if (feet.getY() != support.getY() + 1) continue;
      long dx = feet.getX() - support.getX();
      long dz = feet.getZ() - support.getZ();
      if (dx * dx + dz * dz <= RADIUS * RADIUS) return true;
    }
    return false;
  }
}
