package dev.portalix.client.compat.minecraft;

import dev.portalix.compat.minecraft.ChunkPositions;
import it.unimi.dsi.fastutil.longs.Long2LongMaps;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One bit per loaded chunk. Long sound paths skip whole 8 by 8 regions between portals. */
final class SoundColumns {
  private final Long2LongOpenHashMap regions = new Long2LongOpenHashMap();
  private volatile @Nullable Snapshot snapshot;

  synchronized void set(ChunkPos pos, boolean loaded) {
    int x = ChunkPositions.x(pos), z = ChunkPositions.z(pos);
    long key = ChunkPositions.pack(x >> 3, z >> 3);
    long bit = 1L << ((z & 7) * 8 + (x & 7));
    long old = regions.get(key);
    long mask = loaded ? old | bit : old & ~bit;
    if (mask == old) return;
    if (mask == 0) regions.remove(key);
    else regions.put(key, mask);
    snapshot = null;
  }

  Snapshot snapshot() {
    var current = snapshot;
    if (current != null) return current;
    synchronized (this) {
      if (snapshot == null) snapshot = new Snapshot(regions);
      return snapshot;
    }
  }

  private record Region(int minX, int minZ, long mask) {}

  @FunctionalInterface
  interface Segment {
    boolean clear(int chunkX, int chunkZ, Vec3 from, Vec3 to);
  }

  static final class Snapshot {
    private final Region[] regions;

    private Snapshot(Long2LongOpenHashMap source) {
      regions = new Region[source.size()];
      int i = 0;
      var entries = Long2LongMaps.fastIterator(source);
      while (entries.hasNext()) {
        var entry = entries.next();
        var pos = ChunkPositions.unpack(entry.getLongKey());
        regions[i++] = new Region(ChunkPositions.x(pos) * 128, ChunkPositions.z(pos) * 128, entry.getLongValue());
      }
    }

    boolean clear(SoundColumnRay ray, Segment segment) {
      for (var region : regions) {
        if (!ray.intersects(region.minX, region.minZ, 128)) continue;
        for (long mask = region.mask; mask != 0; mask &= mask - 1) {
          int bit = Long.numberOfTrailingZeros(mask);
          int x = region.minX + (bit & 7) * 16;
          int z = region.minZ + (bit >> 3) * 16;
          if (ray.intersects(x, z, 16) && !segment.clear(x >> 4, z >> 4, ray.entry(), ray.exit())) return false;
        }
      }
      return true;
    }
  }
}
