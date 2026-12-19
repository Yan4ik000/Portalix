package dev.portalix.world.chunk;

import dev.portalix.compat.minecraft.ChunkPositions;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntMaps;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

public final class ChunkViewUnion {
  private ChunkViewUnion() {}

  public static LongOpenHashSet collect(Long2IntMap regions) {
    if (regions.isEmpty()) return new LongOpenHashSet();
    var rows = new Int2ObjectOpenHashMap<LongArrayList>();
    var widthsByRadius = new Int2ObjectOpenHashMap<int[]>();
    for (var region : Long2IntMaps.fastIterable(regions)) {
      long center = region.getLongKey();
      int radius = region.getIntValue();
      int[] widths = widthsByRadius.computeIfAbsent(radius, ChunkViewUnion::rowWidths);
      int x = ChunkPos.getX(center), z = ChunkPos.getZ(center);
      for (int dz = -radius - 1; dz <= radius + 1; dz++) {
        int extent = widths[Math.abs(dz)];
        if (extent < 0) continue;
        rows.computeIfAbsent(z + dz, ignored -> new LongArrayList())
            .add(packInterval(x - extent, x + extent));
      }
    }
    int count = 0;
    for (var row : rows.int2ObjectEntrySet()) {
      var intervals = row.getValue();
      intervals.sort((a, b) -> Integer.compare(intervalStart(a), intervalStart(b)));
      int start = intervalStart(intervals.getLong(0));
      int end = intervalEnd(intervals.getLong(0));
      int merged = 0;
      for (int i = 1; i < intervals.size(); i++) {
        long next = intervals.getLong(i);
        int left = intervalStart(next), right = intervalEnd(next);
        if (left <= end + 1) end = Math.max(end, right);
        else {
          intervals.set(merged++, packInterval(start, end));
          count += end - start + 1;
          start = left;
          end = right;
        }
      }
      intervals.set(merged++, packInterval(start, end));
      count += end - start + 1;
      intervals.size(merged);
    }
    var chunks = new LongOpenHashSet(count);
    for (var row : rows.int2ObjectEntrySet())
      for (long interval : row.getValue())
        addRow(chunks, row.getIntKey(), intervalStart(interval), intervalEnd(interval));
    return chunks;
  }

  // Reuses ChunkPos two-int long packing to store horizontal [startX, endX] spans without allocation.
  private static long packInterval(int startX, int endX) {
    return ChunkPositions.pack(startX, endX);
  }

  private static int intervalStart(long interval) {
    return ChunkPos.getX(interval);
  }

  private static int intervalEnd(long interval) {
    return ChunkPos.getZ(interval);
  }

  private static int[] rowWidths(int radius) {
    int[] widths = new int[radius + 2];
    int width = radius + 1;
    for (int z = 0; z < widths.length; z++) {
      while (width >= 0 && !ChunkTrackingView.isWithinDistance(0, 0, radius, width, z, true))
        width--;
      widths[z] = width;
    }
    return widths;
  }

  private static void addRow(LongOpenHashSet chunks, int z, int start, int end) {
    for (int x = start; x <= end; x++) chunks.add(ChunkPositions.pack(x, z));
  }
}
