package dev.portalix.client.world;

import dev.portalix.compat.minecraft.ChunkPositions;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.SectionPos;

public final class SectionLightUpdates {
  @FunctionalInterface
  public interface DirtySection {
    void mark(int x, int y, int z);
  }

  private final RetainedChunkStorage<?> columns;
  private final Long2IntOpenHashMap buckets = new Long2IntOpenHashMap();

  public SectionLightUpdates(RetainedChunkStorage<?> columns) {
    this.columns = columns;
  }

  public boolean collect(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    // Keep the entire notification on the normal route if it touches a primary column.
    for (int x = minX; x <= maxX; x++)
      for (int z = minZ; z <= maxZ; z++)
        if (columns.get(ChunkPositions.pack(x, z)) == null) return false;

    // The low five bits of a packed SectionPos index a vertical band of 32 sections.
    for (int y = minY; y <= maxY; ) {
      int end = Math.min(maxY, y | 31);
      int mask = (-1 << (y & 31)) & (-1 >>> (31 - (end & 31)));
      for (int x = minX; x <= maxX; x++) {
        for (int z = minZ; z <= maxZ; z++) {
          long bucket = SectionPos.asLong(x, y, z) & -32L;
          int previous = buckets.get(bucket);
          if ((previous | mask) != previous) buckets.put(bucket, previous | mask);
        }
      }
      y = end + 1;
    }
    return true;
  }

  public void drain(DirtySection target) {
    if (buckets.isEmpty()) return;
    var entries = buckets.long2IntEntrySet().fastIterator();
    while (entries.hasNext()) {
      var entry = entries.next();
      long bucket = entry.getLongKey();
      int x = SectionPos.x(bucket), y = SectionPos.y(bucket), z = SectionPos.z(bucket);
      for (int bits = entry.getIntValue(); bits != 0; bits &= bits - 1)
        target.mark(x, y + Integer.numberOfTrailingZeros(bits), z);
    }
    buckets.clear();
  }
}
