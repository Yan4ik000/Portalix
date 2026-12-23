package dev.portalix.mixin.world.tracking;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.SortedArraySet;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DistanceManager.class)
public interface PortalTicketAccessor {

  @Accessor("tickets")
  Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> portalix$tickets();

  @Invoker("addTicket")
  void portalix$add(TicketType<Long> type, ChunkPos pos, int level, Object key);

  @Invoker("removeTicket")
  void portalix$remove(TicketType<Long> type, ChunkPos pos, int level, Object key);
}
