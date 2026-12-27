package dev.portalix.server.portal;

import dev.portalix.PortalixMod;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.platform.RegistryPlatform;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;

public final class PortalWarmTickets {
  private static final int LEVEL = ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING);
  private static final int RADIUS = ChunkLevel.byStatus(FullChunkStatus.FULL) - LEVEL;
  private static final Supplier<TicketType> TYPE = RegistryPlatform.INSTANCE.register(
      Registries.TICKET_TYPE, PortalixMod.id("portal_warm"),
      () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));
  private final Map<ServerLevel, Long2IntOpenHashMap> holders = new HashMap<>();

  static void initialize() {}

  public void retain(ServerLevel level, long column) {
    var columns = holders.computeIfAbsent(level, ignored -> new Long2IntOpenHashMap());
    if (columns.addTo(column, 1) == 0)
      level.getChunkSource().addTicketWithRadius(TYPE.get(), ChunkPositions.unpack(column), RADIUS);
  }

  public void release(ServerLevel level, long column) {
    var columns = holders.get(level);
    if (columns.addTo(column, -1) != 1) return;
    columns.remove(column);
    level.getChunkSource().removeTicketWithRadius(TYPE.get(), ChunkPositions.unpack(column), RADIUS);
    if (columns.isEmpty()) holders.remove(level);
  }

  static final class Replacements {
    private final TicketStorage tickets;

    Replacements(ServerLevel level) {
      tickets = level.getChunkSource().getDataStorage().computeIfAbsent(TicketStorage.TYPE);
    }

    boolean hasReplacement(int x, int z) {
      var warm = TYPE.get();
      if (loadsWithoutWarmth(ChunkPositions.pack(x, z), warm, LEVEL)) return true;
      for (int dx = -1; dx <= 1; dx++)
        for (int dz = -1; dz <= 1; dz++)
          if ((dx != 0 || dz != 0) && loadsWithoutWarmth(ChunkPositions.pack(x + dx, z + dz), warm, LEVEL - 1))
            return true;
      return false;
    }

    private boolean loadsWithoutWarmth(long column, TicketType warm, int maximum) {
      for (var ticket : tickets.getTickets(column))
        if (ticket.getType() != warm && ticket.getType().doesLoad() && ticket.getTicketLevel() <= maximum)
          return true;
      return false;
    }
  }
}
