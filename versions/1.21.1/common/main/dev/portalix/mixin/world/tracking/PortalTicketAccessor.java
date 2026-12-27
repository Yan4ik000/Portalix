package dev.portalix.mixin.world.tracking;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DistanceManager.class)
public interface PortalTicketAccessor {

  @Invoker("addTicket")
  void portalix$add(TicketType<Long> type, ChunkPos pos, int level, Object key);

  @Invoker("removeTicket")
  void portalix$remove(TicketType<Long> type, ChunkPos pos, int level, Object key);
}
