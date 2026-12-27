package dev.portalix.world.chunk;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongUnaryOperator;

/**
 * Tracks chunk delivery lifecycle for a single player and level.
 *
 * <p>Delivery, confirmation and subscription are tracked independently:
 * <ul>
 *   <li>{@link #delivered(long)}: present on the client and not invalidated for refresh.</li>
 *   <li>{@link #received(long)}: delivered and any replacement confirmed by the client.</li>
 *   <li>{@link #subscribed(long)}: present on the client and not queued for retirement.</li>
 *   <li>{@link #watching(long)}: both delivered and subscribed (safe for live updates).</li>
 *   <li>{@link #presentColumns()}: raw set of columns the client currently holds, including
 *       invalidated and retiring columns.</li>
 * </ul>
 */
public final class ChunkDeliveryQueue {
  private final LongOpenHashSet delivered = new LongOpenHashSet();
  private final LongSet present = LongSets.unmodifiable(delivered);
  private final LongOpenHashSet invalidated = new LongOpenHashSet();
  private final LongLinkedOpenHashSet retiring = new LongLinkedOpenHashSet();
  // Batch zero collects replacement packets from both the primary and portal senders.
  private final Long2IntOpenHashMap refreshes = new Long2IntOpenHashMap();
  private final Int2ObjectOpenHashMap<LongOpenHashSet> refreshBatches = new Int2ObjectOpenHashMap<>();
  private boolean retirementTurn = true;

  public ChunkDeliveryQueue() {
    refreshes.defaultReturnValue(-1);
  }

  public void clear() {
    delivered.clear();
    invalidated.clear();
    retiring.clear();
    refreshes.clear();
    refreshBatches.clear();
    retirementTurn = true;
  }

  public void sent(long chunk) {
    delivered.add(chunk);
    retiring.remove(chunk);
    if (invalidated.remove(chunk)) {
      refreshes.put(chunk, 0);
      refreshBatches.computeIfAbsent(0, id -> new LongOpenHashSet()).add(chunk);
    }
  }

  public int pollRefreshPing() {
    var batch = refreshBatches.remove(0);
    if (batch == null) return 0;
    // Negative IDs are reserved for the movement clock.
    int id;
    do {
      id = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
    } while (refreshBatches.containsKey(id));
    for (long chunk : batch) refreshes.put(chunk, id);
    refreshBatches.put(id, batch);
    return id;
  }

  public boolean confirmRefresh(int id) {
    if (id <= 0) return false;
    var batch = refreshBatches.remove(id);
    if (batch == null) return false;
    for (long chunk : batch) refreshes.remove(chunk);
    return true;
  }

  private void discardRefresh(long chunk) {
    int id = refreshes.remove(chunk);
    if (id < 0) return;
    var batch = refreshBatches.get(id);
    batch.remove(chunk);
    if (batch.isEmpty()) refreshBatches.remove(id);
  }

  public boolean requested(long chunk) {
    retiring.remove(chunk);
    return delivered(chunk);
  }

  public boolean delivered(long chunk) {
    return delivered.contains(chunk) && !invalidated.contains(chunk);
  }

  public boolean received(long chunk) {
    return delivered(chunk) && !refreshes.containsKey(chunk);
  }

  public boolean watching(long chunk) {
    return subscribed(chunk) && !invalidated.contains(chunk);
  }

  public boolean subscribed(long chunk) {
    return delivered.contains(chunk) && !retiring.contains(chunk);
  }

  public LongSet presentColumns() {
    return present;
  }

  public void invalidate(long chunk) {
    if (delivered.contains(chunk) && invalidated.add(chunk)) discardRefresh(chunk);
  }

  public boolean forget(long chunk) {
    if (!delivered.remove(chunk)) return false;
    retiring.remove(chunk);
    invalidated.remove(chunk);
    discardRefresh(chunk);
    return true;
  }

  public void retire(long chunk) {
    if (delivered.contains(chunk)) retiring.add(chunk);
  }

  public boolean retiring(long chunk) {
    return retiring.contains(chunk);
  }

  public boolean hasRetirements() {
    return !retiring.isEmpty();
  }

  public Batch select(long[] ready, int quota, int retirementLimit, LongUnaryOperator distance) {
    var forgotten = new LongArrayList();
    var loaded = new LongArrayList();
    int next = 0;
    while (forgotten.size() + loaded.size() < quota) {
      boolean hasLoad = next < ready.length;
      boolean canRetire = !retiring.isEmpty() && forgotten.size() < retirementLimit;
      if (hasLoad
          && (!canRetire || distance.applyAsLong(ready[next]) <= 2 || !retirementTurn)) {
        loaded.add(ready[next++]);
        retirementTurn = true;
      } else if (canRetire) {
        forgotten.add(retireNext());
      } else break;
    }
    return new Batch(forgotten.toLongArray(), loaded.toLongArray());
  }

  public long[] drainRetirements(int limit) {
    var forgotten = new long[Math.min(retiring.size(), limit)];
    for (int i = 0; i < forgotten.length; i++) forgotten[i] = retireNext();
    return forgotten;
  }

  private long retireNext() {
    long chunk = retiring.removeFirstLong();
    delivered.remove(chunk);
    invalidated.remove(chunk);
    discardRefresh(chunk);
    retirementTurn = false;
    return chunk;
  }

  public record Batch(long[] forgotten, long[] loaded) {}
}
