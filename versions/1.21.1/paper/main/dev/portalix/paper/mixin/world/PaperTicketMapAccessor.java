package dev.portalix.paper.mixin.world;

import ca.spottedleaf.concurrentutil.map.ConcurrentLong2ReferenceChainedHashTable;
import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.ChunkHolderManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.SortedArraySet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkHolderManager.class)
public interface PaperTicketMapAccessor {
  @Accessor("tickets")
  ConcurrentLong2ReferenceChainedHashTable<SortedArraySet<Ticket<?>>> portalix$tickets();
}
