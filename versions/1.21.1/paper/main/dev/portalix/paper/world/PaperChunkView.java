package dev.portalix.paper.world;

import ca.spottedleaf.moonrise.common.misc.NearbyPlayers.TrackedChunk;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.mixin.world.tracking.ChunkMapAccessor;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public interface PaperChunkView {
  interface Tickets {
    boolean portalix$loadsColumn(long column);
  }

  @Nullable TrackedChunk portalix$observers(@Nullable TrackedChunk nearby);

  static void columnReady(LevelChunk chunk) {
    var level = (ServerLevel) chunk.getLevel();
    long key = ChunkPositions.pack(chunk.getPos());
    for (var player : level.players()) {
      if (PlayerPortalVisibility.of(player).contains(key))
        ChunkMapAccessor.portalix$markChunkPendingToSend(player, chunk);
    }
  }

  static void columnUnloaded(LevelChunk chunk) {
    var level = (ServerLevel) chunk.getLevel();
    int x = ChunkPositions.x(chunk.getPos()), z = ChunkPositions.z(chunk.getPos());
    // Paper broadcasts updates at FULL while the eight neighbours are also FULL.
    // Losing a neighbour can interrupt changes even when this column stays loaded.
    for (int dx = -1; dx <= 1; dx++)
      for (int dz = -1; dz <= 1; dz++)
        ChunkDeliveryAccess.stopCollectingUpdates(level, ChunkPositions.pack(x + dx, z + dz));
  }

  static void watch(ServerPlayer player, ServerLevel level, long key) {
    var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(key);
    if (holder != null && !holder.moonrise$hasChunkBeenSent(player)) holder.moonrise$addReceivedChunk(player);
  }

  static void unwatch(ServerPlayer player, ServerLevel level, long key) {
    var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(key);
    if (holder != null && holder.moonrise$hasChunkBeenSent(player)) holder.moonrise$removeReceivedChunk(player);
  }
}
