package dev.portalix.gametest.world;

import dev.portalix.client.portal.ClientPortalMovement;
import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.Course;
import java.util.List;

/** Observe the same predicted move and server reply as the local player's movement controller. */
public final class CrossingAck implements AutoCloseable {
  private static CrossingAck active;
  private final Course c;
  private List<PortalLink> expected;
  private long sequence = -1;
  private long sent;
  private long elapsed;
  private boolean answered;
  private boolean confirmed;

  CrossingAck(Course c) {
    this.c = c;
    c.client(mc -> active = this);
  }

  public static void predicted(long sequence, List<PortalLink> links) {
    var ack = active;
    if (ack == null || ack.sequence >= 0 || links.isEmpty()) return;
    ack.expected = List.copyOf(links);
    ack.sequence = sequence;
    ack.sent = System.nanoTime();
  }

  public static void acknowledged(long sequence, boolean accepted, List<PortalLink> actual,
                                  List<PortalLink> corrections) {
    var ack = active;
    if (ack == null || ack.sequence != sequence || ack.answered) return;
    ack.elapsed = System.nanoTime() - ack.sent;
    ack.confirmed = accepted && actual.equals(ack.expected) && corrections.isEmpty();
    ack.answered = true;
  }

  void verify(int latency) {
    c.await("Client received the matching crossing acknowledgment", 60, () -> c.readClient(mc -> answered));
    c.metric("crossingSequence" + latency, sequence);
    c.metric("crossingAckMs" + latency, elapsed / 1e6);
    c.check(confirmed, "Server accepted the predicted route without corrections");
    c.check(elapsed >= latency * 1_000_000L, "The crossing acknowledgment passed through the delay queue");
    c.check(c.readClient(mc -> !ClientPortalMovement.awaitingCrossing()),
        "The client retired the acknowledged crossing");
  }

  @Override public void close() {
    c.client(mc -> active = null);
  }
}
