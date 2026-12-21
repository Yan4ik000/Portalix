package dev.portalix.server.portal;

import dev.portalix.world.chunk.ChunkSendQueue;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import org.jspecify.annotations.Nullable;

/** Admission for loading-only tickets. Simulation and passage safety have their own tickets. */
final class PortalPreviewQueue {
  // Bound unfinished generation, not tickets per tick. A single cold column
  // can keep its neighbours busy for many ticks.
  static final int MAX_LOADING = 32;
  private final LongOpenHashSet loading = new LongOpenHashSet();
  private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
  private LongOpenHashSet active;
  private int priorityBurst;
  private boolean competingRequests;

  /** Replaces the desired column set, mutating {@code columns} in place to subtract active entries. */
  void request(LongOpenHashSet columns, @Nullable LongOpenHashSet previous) {
    active = previous == null ? new LongOpenHashSet() : previous.clone();
    active.retainAll(columns);
    loading.retainAll(columns);
    columns.removeAll(active);
    pending.retainAll(columns);
    if (pending.isEmpty()) {
      priorityBurst = 0;
      competingRequests = false;
    } else if (pending.size() < columns.size()) competingRequests = true;
    pending.addAll(columns);
  }

  boolean finished() {
    return pending.isEmpty() && loading.isEmpty();
  }

  LongOpenHashSet advance(LongPredicate resident, LongUnaryOperator priority) {
    loading.removeIf(resident);
    // Columns shared with a player or another view need a ticket immediately,
    // even if all generation slots are busy. Never mutate the published ticket set.
    var next = active;
    var iterator = pending.iterator();
    while (iterator.hasNext()) {
      long key = iterator.nextLong();
      if (!resident.test(key)) continue;
      if (next == active) next = active.clone();
      next.add(key);
      iterator.remove();
    }
    int capacity = MAX_LOADING - loading.size();
    if (capacity > 0 && !pending.isEmpty()) {
      if (next == active) next = active.clone();
      // When one player keeps moving a portal, reserve one slot per window
      // for the oldest request that survived the change of view.
      if (competingRequests && priorityBurst >= MAX_LOADING) {
        long oldest = pending.removeFirstLong();
        next.add(oldest);
        loading.add(oldest);
        capacity--;
        priorityBurst = 0;
        competingRequests = false;
      }
      var nearest = ChunkSendQueue.nearest(pending, capacity, priority, ignored -> true);
      priorityBurst += nearest.length;
      for (long key : nearest) {
        pending.remove(key);
        next.add(key);
        loading.add(key);
      }
    }
    active = next;
    return next;
  }
}
