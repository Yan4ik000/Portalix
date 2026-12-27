package dev.portalix.world.chunk;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.mixin.world.tracking.ChunkMapAccessor;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public interface ChunkDeliveryAccess {
  static void stopCollectingUpdates(ServerLevel level, long chunk) {
    for (var player : level.players()) {
      var delivery = (ChunkDeliveryAccess) player.connection.chunkSender;
      if (delivery.portalix$delivered(level, chunk)) delivery.portalix$invalidate(player, chunk);
    }
  }

  static void release(ServerPlayer player, long chunk) {
    var delivery = (ChunkDeliveryAccess) player.connection.chunkSender;
    // A portal can disappear before its first column is ready to send.
    if (delivery.portalix$subscribed(ServerLevels.of(player), chunk))
      ChunkMapAccessor.portalix$dropChunk(player, ChunkPositions.unpack(chunk));
  }

  void portalix$enterLevel(ServerPlayer player);

  void portalix$leaveLevel(ServerPlayer player);

  void portalix$forgetColumn(ServerPlayer player, long chunk);

  boolean portalix$subscribed(ServerLevel level, long chunk);

  boolean portalix$watching(ServerLevel level, long chunk);

  boolean portalix$delivered(ServerLevel level, long chunk);

  LongSet portalix$presentColumns(ServerLevel level);

  boolean portalix$retain(ServerPlayer player, long chunk);

  boolean portalix$received(ServerLevel level, long chunk);

  void portalix$confirmRefresh(ServerPlayer player, int id);

  void portalix$invalidate(ServerPlayer player, long chunk);
}
