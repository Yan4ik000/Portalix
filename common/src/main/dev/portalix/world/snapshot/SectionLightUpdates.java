package dev.portalix.world.snapshot;

import it.unimi.dsi.fastutil.longs.AbstractLongSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import java.util.NoSuchElementException;
import net.minecraft.core.SectionPos;

/**
 * Compact set of packed {@code SectionPos} keys grouped into 32-section vertical buckets
 * backed by 32-bit bitmasks.
 */
public final class SectionLightUpdates extends AbstractLongSet {
  private static final long BUCKET_MASK = -32L;
  private final Long2IntOpenHashMap buckets = new Long2IntOpenHashMap();
  private int size;

  @Override
  public boolean add(long section) {
    return add(section & BUCKET_MASK, 1 << ((int) section & 31));
  }

  private boolean add(long bucket, int mask) {
    int previous = buckets.get(bucket);
    int next = previous | mask;
    if (next == previous) return false;
    buckets.put(bucket, next);
    size += Integer.bitCount(next) - Integer.bitCount(previous);
    return true;
  }

  public void addNeighbors(long section) {
    int x = SectionPos.x(section), y = SectionPos.y(section), z = SectionPos.z(section);
    int index = y & 31;
    for (int dz = -1; dz <= 1; dz++) {
      for (int dx = -1; dx <= 1; dx++) {
        long bucket = SectionPos.asLong(x + dx, y, z + dz) & BUCKET_MASK;
        if (index == 0) {
          // Sections 0 and 1 in this bucket plus bit 31 (top section) of the bucket below.
          add(bucket, 0b11);
          add(SectionPos.asLong(x + dx, y - 1, z + dz) & BUCKET_MASK, Integer.MIN_VALUE);
        } else if (index == 31) {
          // Sections 30 and 31 in this bucket plus bit 0 (bottom section) of the bucket above.
          add(bucket, 0b11 << 30);
          add(SectionPos.asLong(x + dx, y + 1, z + dz) & BUCKET_MASK, 1);
        } else {
          // Three adjacent vertical sections: index - 1, index, index + 1.
          add(bucket, 0b111 << (index - 1));
        }
      }
    }
  }

  public void addColumnRange(int x, int minSectionY, int z, int maxSectionY) {
    while (minSectionY <= maxSectionY) {
      int end = Math.min(maxSectionY, minSectionY | 31);
      int mask = (-1 << (minSectionY & 31)) & (-1 >>> (31 - (end & 31)));
      add(SectionPos.asLong(x, minSectionY, z) & BUCKET_MASK, mask);
      minSectionY = end + 1;
    }
  }

  @Override
  public boolean contains(long section) {
    return (buckets.get(section & BUCKET_MASK) & (1 << ((int) section & 31))) != 0;
  }

  @Override
  public boolean remove(long section) {
    long bucket = section & BUCKET_MASK;
    int previous = buckets.get(bucket);
    int next = previous & ~(1 << ((int) section & 31));
    if (next == previous) return false;
    if (next == 0) buckets.remove(bucket);
    else buckets.put(bucket, next);
    size--;
    return true;
  }

  @Override
  public int size() {
    return size;
  }

  @Override
  public void clear() {
    buckets.clear();
    size = 0;
  }

  @Override
  public LongIterator iterator() {
    var entries = buckets.long2IntEntrySet().fastIterator();
    return new LongIterator() {
      private long bucket;
      private int remaining;
      private int last;
      private boolean removable;

      @Override
      public boolean hasNext() {
        return remaining != 0 || entries.hasNext();
      }

      @Override
      public long nextLong() {
        if (remaining == 0) {
          if (!entries.hasNext()) throw new NoSuchElementException();
          var entry = entries.next();
          bucket = entry.getLongKey();
          remaining = entry.getIntValue();
        }
        last = Integer.lowestOneBit(remaining);
        remaining &= ~last;
        removable = true;
        return bucket | Integer.numberOfTrailingZeros(last);
      }

      @Override
      public void remove() {
        if (!removable) throw new IllegalStateException();
        int next = buckets.get(bucket) & ~last;
        if (next == 0) entries.remove();
        else buckets.put(bucket, next);
        size--;
        removable = false;
      }
    };
  }
}
