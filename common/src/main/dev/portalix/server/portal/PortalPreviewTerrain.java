package dev.portalix.server.portal;

import dev.portalix.mixin.world.tracking.ChunkMapAccessor;
import dev.portalix.world.chunk.ChunkViewUnion;
import dev.portalix.world.chunk.PortalChunkObservers;
import dev.portalix.world.chunk.PortalLoadingObservers;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;

/** Loading-only tickets for the combined portal views of all players in each dimension. */
final class PortalPreviewTerrain {
  static final int TICKET_RADIUS =
      ChunkLevel.byStatus(FullChunkStatus.FULL) - ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING);
  private Map<ServerLevel, Long2IntMap> regions = Map.of();
  private final Map<ServerLevel, LongOpenHashSet> tickets = new HashMap<>();
  private final Map<ServerLevel, PortalPreviewQueue> loading = new HashMap<>();

  static void include(Map<ServerLevel, Long2IntMap> levels, ServerLevel level, long center, int radius) {
    var views = levels.computeIfAbsent(level, ignored -> new Long2IntOpenHashMap());
    if (radius > views.get(center)) views.put(center, radius);
  }

  void update(Map<ServerLevel, Long2IntMap> desired, Map<ServerLevel, List<PortalChunkObservers>> priorities) {
    // Turning the camera can change queue priorities even when the footprint stays the same.
    for (var level : regions.keySet())
      if (!desired.containsKey(level)) setPriorities(level, List.of());
    for (var level : desired.keySet()) setPriorities(level, priorities.getOrDefault(level, List.of()));

    if (regions.equals(desired) && loading.isEmpty()) return;
    loading.keySet().retainAll(desired.keySet());
    var columns = new HashMap<>(tickets);
    boolean changed = columns.keySet().retainAll(desired.keySet());
    for (var entry : desired.entrySet()) {
      var level = entry.getKey();
      var views = entry.getValue();
      var previous = tickets.get(level);
      var queue = loading.get(level);
      if (!views.equals(regions.get(level))) {
        if (queue == null) loading.put(level, queue = new PortalPreviewQueue());
        queue.request(ChunkViewUnion.collect(views), previous);
      }
      if (queue == null) continue;
      var observers = priorities.getOrDefault(level, List.of());
      var chunks = (ChunkMapAccessor) level.getChunkSource().chunkMap;
      var next = queue.advance(
          key -> {
            // A FULL column alone may be the outer neighbour of another ticket.
            // Its ticking future also covers the neighbours needed for delivery.
            var holder = chunks.portalix$getVisibleChunk(key);
            return holder != null && holder.getTickingChunk() != null;
          },
          PortalChunkObservers.previewPriorities(observers));
      if (queue.finished()) loading.remove(level);
      if (previous != next) {
        columns.put(level, next);
        changed = true;
      }
    }
    regions = desired;
    if (changed) PortalChunkTracker.updatePreviewTickets(tickets, columns);
  }

  private static void setPriorities(ServerLevel level, List<PortalChunkObservers> priorities) {
    if (level.getChunkSource().chunkMap.getDistanceManager() instanceof PortalLoadingObservers observers)
      observers.portalix$loadingPriorities(priorities);
  }
}
