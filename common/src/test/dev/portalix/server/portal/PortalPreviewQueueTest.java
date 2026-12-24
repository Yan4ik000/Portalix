package dev.portalix.server.portal;

import static dev.portalix.server.portal.PortalPreviewQueue.MAX_LOADING;
import static org.junit.jupiter.api.Assertions.*;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;

class PortalPreviewQueueTest {
  @Test void newlyResidentColumnsBypassGenerationAndFreedSlotsFollowTheCurrentView() {
    var queue = new PortalPreviewQueue();
    int last = MAX_LOADING * 2;
    queue.request(columns(1, last), null);
    var tickets = queue.advance(key -> false, key -> key);
    assertEquals(columns(1, MAX_LOADING), tickets);
    assertSame(tickets, queue.advance(key -> false, key -> -key));

    var resident = LongOpenHashSet.of(1, last - 1);
    var next = queue.advance(resident::contains, key -> -key);
    assertEquals(MAX_LOADING + 2, next.size());
    assertTrue(next.contains(last));
    assertTrue(next.contains(last - 1));
    // The tracker still needs the old set to install the ticket difference.
    assertEquals(columns(1, MAX_LOADING), tickets);
    assertEquals(columns(1, last), queue.advance(key -> true, key -> key));
    assertTrue(queue.finished());
  }

  @Test void movingTheViewRetainsOverlappingWorkAndCancelsObsoleteRequests() {
    var queue = new PortalPreviewQueue();
    queue.request(columns(1, MAX_LOADING), null);
    var first = queue.advance(key -> false, key -> key);
    assertFalse(queue.finished());
    queue.request(columns(2, MAX_LOADING + 4), first);
    var moved = queue.advance(key -> false, key -> -key);
    var expected = columns(2, MAX_LOADING);
    expected.add(MAX_LOADING + 4);
    assertEquals(expected, moved);

    queue.request(columns(-2, -1), moved);
    assertEquals(columns(-2, -1), queue.advance(key -> false, key -> key));
    assertFalse(queue.finished());
    queue.advance(key -> true, key -> key);
    assertTrue(queue.finished());
  }

  @Test void replacingOneViewCannotStarveAnotherViewsDistantColumn() {
    var queue = new PortalPreviewQueue();
    long distant = Long.MAX_VALUE;
    LongOpenHashSet tickets = null;
    for (int i = 0; i < 4; i++) {
      var cameras = columns(i * MAX_LOADING, (i + 1) * MAX_LOADING - 1);
      cameras.add(distant);
      queue.request(cameras, tickets);
      tickets = queue.advance(key -> false, key -> key);
      assertEquals(MAX_LOADING, tickets.size());
      if (tickets.contains(distant)) return;
    }
    fail("A stationary view made no progress as the other player moved");
  }

  private static LongOpenHashSet columns(int first, int last) {
    var keys = new LongOpenHashSet();
    for (int i = first; i <= last; i++) keys.add(i);
    return keys;
  }
}
