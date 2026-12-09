package dev.portalix.world.snapshot;

import static org.junit.jupiter.api.Assertions.*;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Random;
import net.minecraft.world.level.chunk.DataLayer;
import org.junit.jupiter.api.Test;

class LightSectionSnapshotTest {
  @Test
  void recentlyReadColumnSurvivesOnlyInTheSnapshotThatStillOwnsIt() {
    var before = new DataLayer(9);
    var after = new DataLayer(6);
    var writable = new LightSectionSnapshot(new Long2ObjectOpenHashMap<>());
    writable.put(-1, before);
    assertSame(before, writable.get(-1));
    var published = writable.copy();
    assertSame(before, published.get(-1));

    assertSame(before, writable.remove(-1));
    assertNull(writable.get(-1));
    assertSame(before, published.get(-1));
    writable.put(-2, after);
    assertSame(after, writable.get(-2));
    assertNull(writable.get(-1));
    assertNull(published.get(-2));
    assertSame(before, published.get(-1));
  }

  @Test
  void independentSnapshotsRetainEveryColumnAcrossUpdatesAndRemovals() {
    var initial = new Long2ObjectOpenHashMap<DataLayer>();
    for (int i = -100; i <= 100; i++) initial.put(i * 8192L + (i & 31), new DataLayer(i & 15));
    var current = new LightSectionSnapshot(initial);
    var reference = new HashMap<Long, DataLayer>(initial);
    var frozen = current.copy();
    var frozenReference = new HashMap<>(reference);
    var random = new Random(0x4c49474854L);
    for (int operation = 0; operation < 64; operation++) {
      long section = random.nextInt(-100, 101) * 8192L + random.nextInt(32);
      if (operation % 3 == 0) assertSame(reference.remove(section), current.remove(section));
      else {
        var layer = new DataLayer(operation & 15);
        assertSame(reference.put(section, layer), current.put(section, layer));
      }
      assertSame(reference.get(section), current.get(section));
      assertSame(frozenReference.get(section), frozen.get(section));
    }
    for (var entry : reference.entrySet()) assertSame(entry.getValue(), current.get(entry.getKey()));
    for (var entry : frozenReference.entrySet()) assertSame(entry.getValue(), frozen.get(entry.getKey()));
    var branch = frozen.copy();
    for (long section : frozenReference.keySet()) branch.remove(section);
    for (long section : frozenReference.keySet()) {
      assertFalse(branch.contains(section));
      assertSame(frozenReference.get(section), frozen.get(section));
    }
  }

  @Test
  void skyLightCacheTracksCopiedAndSubdividedColumns() {
    var columns = new Long2IntOpenHashMap();
    columns.defaultReturnValue(-3);
    for (int i = -5000; i <= 5000; i++) columns.put((long) i << 20, i);
    var writable = new SkyLightColumnSnapshot(columns);
    var published = writable.copy();
    for (int i = -5000; i <= 5000; i += 5) {
      long column = (long) i << 20;
      assertEquals(i, writable.get(column));
      assertEquals(i, published.get(column));
      assertEquals(i, writable.remove(column));
      assertEquals(-3, writable.get(column));
      assertEquals(-3, writable.put(column, 60));
      assertEquals(60, writable.get(column));
      assertEquals(i, published.get(column));
    }
    writable.defaultReturnValue(-5);
    assertEquals(-5, writable.get(777777));
    assertEquals(-3, published.get(777777));
    assertEquals(-3, writable.get(-3L << 20));
    for (int i = 5001; i <= 14000; i++) {
      long column = (long) i << 20;
      assertEquals(-5, writable.put(column, i));
      assertEquals(-3, published.get(column));
      assertEquals(i, writable.get(column));
    }
    for (int i = -5000; i <= 14000; i++) {
      long column = (long) i << 20;
      assertEquals(i <= 5000 && i % 5 == 0 ? 60 : i, writable.get(column));
      assertEquals(i <= 5000 ? i : -3, published.get(column));
    }
  }
}
