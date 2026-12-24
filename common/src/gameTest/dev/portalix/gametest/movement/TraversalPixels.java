package dev.portalix.gametest.movement;

import dev.portalix.gametest.Course;
import java.awt.image.BufferedImage;
import java.util.Map;

/** A diagonally viewed emerald target stays in front of the camera on both sides of the crossing. */
public final class TraversalPixels implements AutoCloseable {
  private static volatile TraversalPixels active;
  private volatile boolean near;
  private long sampledTick = -1;
  private int samples;
  private int missing;
  private double minimum = 1;
  private int[] weakest;

  TraversalPixels() {
    active = this;
  }

  static void distance(double distance) {
    var probe = active;
    if (probe != null) probe.near = distance < .16;
  }

  // The image callback can arrive after the camera has moved away from this portal.
  public static TraversalPixels request(long tick) {
    var probe = active;
    if (probe == null || !probe.near || probe.sampledTick == tick) return null;
    probe.sampledTick = tick;
    return probe;
  }

  public synchronized void inspect(int[] pixels) {
    int total = 0, green = 0;
    for (int y = -50; y <= 50; y += 3) {
      for (int x = -50; x <= 50; x += 3) {
        if (Math.abs(x) < 24 && Math.abs(y) < 24) continue;
        int color = pixels[(513 + y) * 1824 + 912 + x];
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        if (g > r + 20 && g > b + 5) green++;
        total++;
      }
    }
    samples++;
    double fraction = (double) green / total;
    if (weakest == null || fraction < minimum) {
      minimum = fraction;
      weakest = pixels;
    }
    if (fraction < .25) missing++;
  }

  @Override public void close() {
    active = null;
  }

  synchronized void verify(Course c) {
    c.metric("crossingTarget", Map.of("frames", samples, "missing", missing, "minimumFraction", minimum));
    if (weakest != null) {
      var frame = new BufferedImage(1824, 1026, BufferedImage.TYPE_INT_RGB);
      frame.setRGB(0, 0, 1824, 1026, weakest, 0, 1824);
      c.save("diagonal-lowest-visibility", frame);
    }
    c.check(samples >= 10 && missing == 0, "Emerald target remained visible across the portal plane");
  }
}
