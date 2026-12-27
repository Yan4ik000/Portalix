package dev.portalix.world.chunk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ChunkDeliveryQueueTest {
  @Test void arrivingChunksNearTheExitPreemptRetirementWithoutStarvingDistantLoads() {
    var queue = new ChunkDeliveryQueue();
    for (long column : new long[] {-7, -8, -9}) {
      queue.sent(column);
      queue.retire(column);
    }
    var first = queue.select(new long[] {0, 1, 2, 8}, 4, 2, Math::abs);
    assertArrayEquals(new long[] {0, 1, 2}, first.loaded());
    assertArrayEquals(new long[] {-7}, first.forgotten());
    var second = queue.select(new long[] {8, 9}, 3, 1, Math::abs);
    assertArrayEquals(new long[] {8, 9}, second.loaded());
    assertArrayEquals(new long[] {-8}, second.forgotten());
    assertTrue(queue.requested(-9));
    assertFalse(queue.hasRetirements());
    assertThrows(UnsupportedOperationException.class, () -> queue.presentColumns().remove(-9L));
  }

  @Test void invalidatingThenRevisitingAColumnRequiresANewDelivery() {
    var queue = new ChunkDeliveryQueue();
    queue.sent(81);
    queue.retire(81);
    queue.invalidate(81);
    assertFalse(queue.requested(81));
    assertTrue(queue.subscribed(81));
    assertFalse(queue.watching(81));
    assertFalse(queue.hasRetirements());
    queue.sent(81);
    assertTrue(queue.watching(81));
    assertFalse(queue.received(81));
    int ping = queue.pollRefreshPing();
    assertTrue(ping > 0);
    assertTrue(queue.confirmRefresh(ping));
    assertTrue(queue.received(81));
  }

  @Test void onlyTheLastReplacementOfEachColumnCanConfirmAView() {
    var queue = new ChunkDeliveryQueue();
    for (long column : new long[] {1, 2}) {
      queue.sent(column);
      assertTrue(queue.received(column));
      queue.invalidate(column);
      assertFalse(queue.received(column));
      queue.sent(column);
    }
    int first = queue.pollRefreshPing();
    assertEquals(0, queue.pollRefreshPing());
    queue.invalidate(1);
    queue.sent(1);
    int second = queue.pollRefreshPing();
    assertTrue(queue.confirmRefresh(first));
    assertTrue(queue.received(2));
    assertFalse(queue.received(1));
    assertTrue(queue.confirmRefresh(second));
    assertTrue(queue.received(1));
  }

  @Test void forgottenColumnsCannotConfirmNewDeliveriesAtTheSameCoordinates() {
    var queue = new ChunkDeliveryQueue();
    queue.sent(1);
    queue.invalidate(1);
    queue.sent(1);
    queue.retire(1);
    queue.drainRetirements(1);
    assertEquals(0, queue.pollRefreshPing());

    queue.sent(1);
    queue.invalidate(1);
    queue.sent(1);
    int ping = queue.pollRefreshPing();
    assertTrue(ping > 0);
    queue.forget(1);
    queue.sent(1);
    assertFalse(queue.confirmRefresh(ping));
    assertTrue(queue.received(1));
  }

  @Test void randomTravelAndDisconnectsAgreeWithAnOrderedReferenceSet() {
    long seed = Long.getLong("portalix.seed", 381254L);
    var rng = new Random(seed);
    var queue = new ChunkDeliveryQueue();
    var visible = new HashSet<Long>();
    var stale = new HashSet<Long>();
    var pending = new LinkedHashSet<Long>();
    for (int i = 0; i < 10000; i++) {
      long key = rng.nextInt(65) - 32;
      String context = "seed=" + seed + " step=" + i + " column=" + key;
      switch (rng.nextInt(11)) {
        case 0, 1, 2 -> {
          visible.add(key);
          stale.remove(key);
          pending.remove(key);
          queue.sent(key);
        }
        case 3, 4 -> {
          if (visible.contains(key)) pending.add(key);
          queue.retire(key);
        }
        case 5 -> {
          if (visible.contains(key)) stale.add(key);
          queue.invalidate(key);
        }
        case 6, 7 -> {
          pending.remove(key);
          assertEquals(visible.contains(key) && !stale.contains(key), queue.requested(key), context);
        }
        case 8 -> {
          int limit = rng.nextInt(5);
          var forgotten = new ArrayList<Long>();
          while (forgotten.size() < limit && !pending.isEmpty()) {
            long next = pending.removeFirst();
            stale.remove(next);
            visible.remove(next);
            forgotten.add(next);
          }
          assertArrayEquals(forgotten.stream().mapToLong(Long::longValue).toArray(),
              queue.drainRetirements(limit), context);
        }
        case 9 -> {
          pending.remove(key);
          stale.remove(key);
          assertEquals(visible.remove(key), queue.forget(key), context);
        }
        default -> {
          if (rng.nextInt(15) == 0) {
            queue.clear();
            visible.clear();
            stale.clear();
            pending.clear();
          }
        }
      }
      assertEquals(visible, queue.presentColumns(), context);
      assertEquals(pending.contains(key), queue.retiring(key), context);
      assertEquals(visible.contains(key) && !stale.contains(key) && !pending.contains(key),
          queue.watching(key), context);
    }
  }
}
