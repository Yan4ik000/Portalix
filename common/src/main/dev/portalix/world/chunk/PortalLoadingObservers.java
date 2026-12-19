package dev.portalix.world.chunk;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public interface PortalLoadingObservers {
  void portalix$loadingDelayChanged(ServerPlayer player);

  void portalix$loadingPriorities(List<PortalChunkObservers> priorities);
}
