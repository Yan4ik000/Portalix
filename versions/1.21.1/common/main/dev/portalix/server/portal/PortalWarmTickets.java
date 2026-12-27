package dev.portalix.server.portal;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.mixin.world.tracking.PortalTicketAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import org.jspecify.annotations.Nullable;

public final class PortalWarmTickets {
  private static final int LEVEL = ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING);
  private static final TicketType<Long> TYPE = TicketType.create("portalix:warm", Long::compare);
  private final Map<ServerLevel, Long2IntOpenHashMap> holders = new HashMap<>();

  static void initialize() {}

  public void retain(ServerLevel level, long column) {
    var columns = holders.computeIfAbsent(level, ignored -> new Long2IntOpenHashMap());
    if (columns.addTo(column, 1) == 0)
      ((PortalTicketAccessor) level.getChunkSource().chunkMap.getDistanceManager()).portalix$add(TYPE, ChunkPositions.unpack(column), LEVEL, column);
  }

  public void release(ServerLevel level, long column) {
    var columns = holders.get(level);
    if (columns.addTo(column, -1) != 1) return;
    columns.remove(column);
    ((PortalTicketAccessor) level.getChunkSource().chunkMap.getDistanceManager()).portalix$remove(TYPE, ChunkPositions.unpack(column), LEVEL, column);
    if (columns.isEmpty()) holders.remove(level);
  }

  public interface Sources {
    boolean portalix$loadsWithoutWarmth(long column, int maximum);
  }

  public static boolean loadsWithoutWarmth(@Nullable Iterable<Ticket<?>> tickets, int maximum) {
    if (tickets == null) return false;
    for (var ticket : tickets)
      if (ticket.getType() != TYPE && ticket.getTicketLevel() <= maximum) return true;
    return false;
  }

  static final class Replacements {
    private final Sources tickets;

    Replacements(ServerLevel level) {
      tickets = (Sources) level.getChunkSource().chunkMap.getDistanceManager();
    }

    boolean hasReplacement(int x, int z) {
      if (tickets.portalix$loadsWithoutWarmth(ChunkPositions.pack(x, z), LEVEL)) return true;
      for (int dx = -1; dx <= 1; dx++)
        for (int dz = -1; dz <= 1; dz++)
          if ((dx != 0 || dz != 0)
              && tickets.portalix$loadsWithoutWarmth(ChunkPositions.pack(x + dx, z + dz), LEVEL - 1))
            return true;
      return false;
    }
  }
}
