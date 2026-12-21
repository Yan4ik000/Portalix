package dev.portalix.server.portal;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.portal.PortalViewTransition;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

/** Already delivered terrain kept available for another crossing, independent of portal identities. */
final class PortalWarmTerrain {
  private static final int RELEASES_PER_TICK = (int) Math.round(16 / PortalViewTransition.SLOWDOWN);
  private final LongLinkedOpenHashSet retiring = new LongLinkedOpenHashSet();
  private long lastRelease = Long.MIN_VALUE;
  private final Long2ObjectOpenHashMap<Departure> columns = new Long2ObjectOpenHashMap<>();
  private final ArrayList<Departure> departures = new ArrayList<>();

  private final LongConsumer acquire;
  private final LongPredicate canRelease;
  private final LongConsumer release;
  private int capacity;

  PortalWarmTerrain(LongConsumer acquire, LongPredicate canRelease, LongConsumer release) {
    this.acquire = acquire;
    this.canRelease = canRelease;
    this.release = release;
  }

  boolean contains(long column) {
    return columns.containsKey(column);
  }

  void crossed(ChunkPos source, ChunkPos target, ChunkTrackingView primary, int viewDistanceLimit,
      int sourceRadius, int returnRadius, int arrivalRadius, long tick,
      LongSet delivered, LongPredicate stillEligible) {
    boolean revisit = !columns.isEmpty() || source.getChessboardDistance(target) <= 2 * (viewDistanceLimit + 1);
    // Claim every current column before considering eviction. An older view cannot
    // spend the space needed by the view that just became the return portal.
    capture(source, primary, viewDistanceLimit, sourceRadius, returnRadius, tick, delivered, stillEligible);
    int width = 2 * viewDistanceLimit + 3;
    capacity = width * width;
    if (revisit && !source.equals(target) && !columns.isEmpty()) {
      // These columns bridge the delayed primary subscription at the destination.
      capacity += capture(target, ChunkTrackingView.EMPTY, viewDistanceLimit, arrivalRadius, arrivalRadius,
          tick, columns.keySet(), stillEligible);
    }
    departures.removeIf(old -> old.columns.isEmpty());
    trimHistory(tick);
  }

  private int capture(ChunkPos center, ChunkTrackingView primary, int viewDistanceLimit, int sourceRadius,
      int previewRadius, long tick, LongSet delivered, LongPredicate stillEligible) {
    var departure = new Departure(center, tick, previewRadius);
    // The last published player view may be offset from the aperture. In a multi-hop
    // move it may instead belong to a different region altogether.
    boolean primaryHere = primary.contains(center);
    var keys = delivered.iterator();
    while (keys.hasNext()) {
      long key = keys.nextLong();
      int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
      boolean tracked = primary.contains(x, z);
      if (!(primaryHere && tracked)
          && !ChunkTrackingView.isWithinDistance(ChunkPositions.x(center), ChunkPositions.z(center), viewDistanceLimit, x, z, true))
        continue;
      var previous = columns.get(key);
      if (previous == null && !tracked
          && !ChunkTrackingView.isWithinDistance(ChunkPositions.x(center), ChunkPositions.z(center), sourceRadius, x, z, true))
        continue;
      if (!stillEligible.test(key)) continue;
      if (previous == null) acquire.accept(key);
      else {
        retiring.remove(key);
        previous.columns.remove(key);
      }
      pin(departure, key);
    }
    departure.remainingRadius = departure.radius;
    if (!departure.columns.isEmpty()) departures.add(departure);
    return departure.columns.size();
  }

  private void pin(Departure departure, long key) {
    columns.put(key, departure);
    departure.columns.add(key);
    while (!ChunkTrackingView.isWithinDistance(ChunkPositions.x(departure.center), ChunkPositions.z(departure.center),
        departure.radius, ChunkPos.getX(key), ChunkPos.getZ(key), true)) departure.radius++;
  }

  private void trimHistory(long tick) {
    if (columns.size() <= capacity) return;
    // A chain can briefly contain multiple views still inside their mandatory hold.
    // Drain expired history first, oldest view first and from its outside in.
    int excess = columns.size() - capacity - retiring.size();
    if (excess > 0) {
      var views = departures.iterator();
      while (views.hasNext() && excess > 0) {
        var old = views.next();
        if (tick - old.tick < PortalViewTransition.LOAD_DELAY_TICKS) break;
        if (old.columns.size() <= excess) {
          excess -= old.columns.size();
          retiring.addAll(old.columns);
          old.columns.clear();
          views.remove();
        } else {
          var outer = new LongArrayList(old.columns);
          outer.sort((long a, long b) -> Integer.compare(old.distanceSquared(b), old.distanceSquared(a)));
          for (int i = 0; i < excess; i++) {
            long key = outer.getLong(i);
            old.columns.remove(key);
            retiring.add(key);
          }
          break;
        }
      }
    }
    drain(columns.size() - capacity);
  }

  void advance(long tick, int limit) {
    if (columns.isEmpty()) return;
    var views = departures.iterator();
    while (views.hasNext()) {
      var departure = views.next();
      long elapsed = tick - departure.tick;
      if (elapsed < PortalViewTransition.LOAD_DELAY_TICKS) break;
      int preview = Math.min(departure.previewRadius, limit);
      int radius = Math.min(departure.radius, (int) Math.ceil(
          PortalViewTransition.retainedRadius(departure.radius, elapsed, preview, limit)));
      if (radius <= preview) radius = 0;
      if (radius >= departure.remainingRadius) continue;
      departure.remainingRadius = radius;
      var remaining = departure.columns.iterator();
      while (remaining.hasNext()) {
        long key = remaining.nextLong();
        if (radius > 0 && ChunkTrackingView.isWithinDistance(ChunkPositions.x(departure.center), ChunkPositions.z(departure.center),
            radius, ChunkPos.getX(key), ChunkPos.getZ(key), true)) continue;
        remaining.remove();
        retiring.add(key);
      }
      if (departure.columns.isEmpty()) views.remove();
    }
    if (tick == lastRelease) return;
    lastRelease = tick;
    if (columns.size() > capacity) trimHistory(tick);
    else drain(RELEASES_PER_TICK);
  }

  private void drain(int budget) {
    budget = Math.min(budget, retiring.size());
    for (int i = 0; i < budget; i++) {
      long key = retiring.removeFirstLong();
      if (!canRelease.test(key)) {
        retiring.add(key);
        continue;
      }
      columns.remove(key);
      release.accept(key);
    }
  }

  void clear(LongConsumer onRelease) {
    var keys = columns.keySet().iterator();
    while (keys.hasNext()) {
      long key = keys.nextLong();
      keys.remove();
      onRelease.accept(key);
    }
    retiring.clear();
    departures.clear();
  }

  private static final class Departure {
    final ChunkPos center;
    final long tick;
    final LongOpenHashSet columns = new LongOpenHashSet();
    final int previewRadius;
    int radius;
    int remainingRadius;

    Departure(ChunkPos center, long tick, int previewRadius) {
      this.center = center;
      this.tick = tick;
      this.previewRadius = previewRadius;
    }

    int distanceSquared(long key) {
      int x = ChunkPos.getX(key) - ChunkPositions.x(center);
      int z = ChunkPos.getZ(key) - ChunkPositions.z(center);
      return x * x + z * z;
    }
  }
}
