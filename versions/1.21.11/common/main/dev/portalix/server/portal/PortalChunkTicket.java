package dev.portalix.server.portal;

import dev.portalix.PortalixMod;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.platform.RegistryPlatform;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;

enum PortalChunkTicket {
  SIMULATION("portal_simulation", () -> new TicketType(0,
      TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE)),
  PREPARATION("portal_preparation", () -> new TicketType(0, TicketType.FLAG_LOADING)),
  PREVIEW("portal_preview", () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

  private final Supplier<TicketType> type;

  PortalChunkTicket(String name, Supplier<TicketType> factory) {
    type = RegistryPlatform.INSTANCE.register(
        Registries.TICKET_TYPE, PortalixMod.id(name), factory);
  }

  static void initialize() {
    PortalWarmTickets.initialize();
  }

  void update(ServerLevel level, LongOpenHashSet previous, LongOpenHashSet next, int radius) {
    if (previous == next) return;
    var ticket = type.get();
    for (long key : previous)
      if (!next.contains(key))
        level.getChunkSource().removeTicketWithRadius(ticket, ChunkPositions.unpack(key), radius);
    for (long key : next)
      if (!previous.contains(key))
        level.getChunkSource().addTicketWithRadius(ticket, ChunkPositions.unpack(key), radius);
  }
}
