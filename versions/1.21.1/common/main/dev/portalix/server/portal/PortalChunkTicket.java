package dev.portalix.server.portal;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.mixin.world.tracking.PortalTicketAccessor;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;

enum PortalChunkTicket {
  SIMULATION("portalix:simulation"),
  PREPARATION("portalix:preparation"),
  PREVIEW("portalix:preview");

  private final TicketType<Long> type;

  PortalChunkTicket(String name) {
    type = TicketType.create(name, Long::compare);
  }

  static void initialize() {
    PortalWarmTickets.initialize();
  }

  void update(ServerLevel level, LongOpenHashSet previous, LongOpenHashSet next, int radius) {
    // Region tickets additionally update the ticking tracker. Preparation only loads terrain.
    var loading = (PortalTicketAccessor) level.getChunkSource().chunkMap.getDistanceManager();
    int ticketLevel = ChunkLevel.byStatus(FullChunkStatus.FULL) - radius;
    if (this == SIMULATION && !next.isEmpty()) level.resetEmptyTime();
    if (previous == next) return;
    for (long key : previous) {
      if (next.contains(key)) continue;
      var pos = ChunkPositions.unpack(key);
      if (this == SIMULATION) level.getChunkSource().removeRegionTicket(type, pos, radius, key);
      else loading.portalix$remove(type, pos, ticketLevel, key);
    }
    for (long key : next) {
      if (previous.contains(key)) continue;
      var pos = ChunkPositions.unpack(key);
      if (this == SIMULATION) level.getChunkSource().addRegionTicket(type, pos, radius, key);
      else loading.portalix$add(type, pos, ticketLevel, key);
    }
  }
}
