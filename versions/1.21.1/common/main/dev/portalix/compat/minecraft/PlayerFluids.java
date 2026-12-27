package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityAccessor;
import dev.portalix.platform.PortalPlatform;
import net.minecraft.server.level.ServerPlayer;

final class PlayerFluids {
  private PlayerFluids() {}

  static void refresh(ServerPlayer player) {
    var access = (EntityAccessor) player;
    boolean inWater = PortalPlatform.INSTANCE.refreshPlayerFluids(player);
    if (inWater) {
      player.resetFallDistance();
      if (!player.isInWater() && !access.portalix$firstTick()) access.portalix$waterSplash();
    }
    access.portalix$wasTouchingWater(inWater);
  }
}
