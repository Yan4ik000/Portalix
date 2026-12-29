package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityAccessor;
import dev.portalix.platform.PortalPlatform;
import net.minecraft.server.level.ServerPlayer;

final class PlayerFluids {
  private PlayerFluids() {}

  static void refresh(ServerPlayer player) {
    if (PortalPlatform.INSTANCE.refreshPlayerFluids(player)) player.resetFallDistance();
    var access = (EntityAccessor) player;
    var fluids = access.portalix$fluidInteraction();
    if (!access.portalix$firstTick()) fluids.forEnteredFluids(access::portalix$onEnterFluid);
  }
}
