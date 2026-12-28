package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.ChunkHolderManager;
import dev.portalix.server.portal.PortalWarmTickets;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(DistanceManager.class)
abstract class PaperTicketMixin implements PortalWarmTickets.Sources {
  @Shadow public abstract ChunkHolderManager getChunkHolderManager();

  @Override
  public boolean portalix$loadsWithoutWarmth(long column, int maximum) {
    var manager = getChunkHolderManager();
    // Moonrise can replace a ticket while a different region is processing a chunk task.
    var lock = manager.ticketLockArea.lock(ChunkPos.getX(column), ChunkPos.getZ(column));
    try {
      var tickets = ((PaperTicketMapAccessor) (Object) manager).portalix$tickets();
      return PortalWarmTickets.loadsWithoutWarmth(tickets.get(column), maximum);
    } finally {
      if (lock != null) manager.ticketLockArea.unlock(lock);
    }
  }
}
