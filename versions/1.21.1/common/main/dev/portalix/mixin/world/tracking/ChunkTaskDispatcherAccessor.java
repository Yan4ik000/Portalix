package dev.portalix.mixin.world.tracking;

import java.util.Map;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.util.thread.ProcessorHandle;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.util.thread.StrictQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkTaskPriorityQueueSorter.class)
public interface ChunkTaskDispatcherAccessor {
  @Accessor("queues")
  Map<ProcessorHandle<?>, ChunkTaskPriorityQueue<?>> portalix$queues();

  @Accessor("mailbox")
  ProcessorMailbox<StrictQueue.IntRunnable> portalix$dispatcher();
}
