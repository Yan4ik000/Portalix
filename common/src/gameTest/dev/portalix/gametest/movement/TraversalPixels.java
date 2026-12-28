package dev.portalix.gametest.movement;

import dev.portalix.gametest.Course;
import java.awt.image.BufferedImage;
import java.util.Map;

/** Track the same visible targets on both sides of a camera transition. */
public final class TraversalPixels implements AutoCloseable {
  private enum Target { DIAGONAL, NESTED, EXIT }

  private static volatile TraversalPixels active;
  private volatile boolean sampling;
  private final Target target;
  private int samples;
  private int missing;
  private double minimum = 1;
  private double weakestGreen = Double.POSITIVE_INFINITY;
  private double totalGreen;
  private int[] weakest;

  private TraversalPixels(Target target) {
    this.target = target;
    active = this;
  }

  static TraversalPixels crossing() {
    return new TraversalPixels(Target.DIAGONAL);
  }

  static void trackNested(Course c, Runnable move) {
    track(Target.NESTED, move).verify(c, "nestedTarget", "nested",
        "Emerald target remained visible through both portals during motion");
  }

  static void trackExit(Course c, Runnable move) {
    track(Target.EXIT, move).verify(c, "exitTarget", "occluded",
        "The ender chest and hopper stay visible across the portal plane");
  }

  private static TraversalPixels track(Target target, Runnable move) {
    var probe = new TraversalPixels(target);
    try (probe) {
      probe.sampling = true;
      move.run();
    }
    return probe;
  }

  static void distance(double distance) {
    var probe = active;
    if (probe != null) probe.sampling = distance < .16;
  }

  // A single frame can lose the portal image between two consecutive game ticks.
  public static TraversalPixels request() {
    var probe = active;
    return probe != null && probe.sampling ? probe : null;
  }

  public synchronized void inspect(int[] pixels) {
    // Both the separately rendered chest and the hopper mesh cover the emerald backdrop.
    double fraction = target == Target.EXIT
        ? Math.min(darkFraction(pixels, 470), darkFraction(pixels, 604))
        : greenFraction(pixels, 912);
    if (target == Target.DIAGONAL) {
      // At an oblique angle the panel by the lapis stripe can vanish while the center stays visible.
      fraction = Math.min(fraction, greenFraction(pixels, 1276));
      double green = panelContrast(pixels);
      totalGreen += green;
      if (green < weakestGreen && missing == 0) weakest = pixels;
      weakestGreen = Math.min(weakestGreen, green);
    } else if (weakest == null || fraction < minimum) {
      weakest = pixels;
    }
    if (fraction < .25) {
      if (fraction < minimum) weakest = pixels;
      missing++;
    }
    samples++;
    minimum = Math.min(minimum, fraction);
  }

  private static double darkFraction(int[] pixels, int center) {
    int total = 0, dark = 0;
    for (int y = center - 15; y <= center + 15; y += 2) {
      for (int x = 882; x <= 942; x += 2) {
        int color = pixels[y * 1824 + x];
        int r = color >> 16 & 255, g = color >> 8 & 255;
        if (g < 110 && g < r + 45) dark++;
        total++;
      }
    }
    return (double) dark / total;
  }

  // A translucent cloud over the upper part of the right panel still passes the green pixel test.
  private static double panelContrast(int[] pixels) {
    int total = 0, samples = 0;
    for (int y = 392; y < 472; y += 3) {
      for (int x = 1226; x < 1326; x += 3) {
        int color = pixels[y * 1824 + x];
        total += (color >> 8 & 255) - (color >> 16 & 255);
        samples++;
      }
    }
    return (double) total / samples;
  }

  private static double greenFraction(int[] pixels, int center) {
    int total = 0, green = 0;
    for (int y = -50; y <= 50; y += 3) {
      for (int x = -50; x <= 50; x += 3) {
        if (Math.abs(x) < 24 && Math.abs(y) < 24) continue;
        int color = pixels[(513 + y) * 1824 + center + x];
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        if (g > r + 20 && g > b + 5) green++;
        total++;
      }
    }
    return (double) green / total;
  }

  @Override public void close() {
    active = null;
  }

  void verify(Course c) {
    verify(c, "crossingTarget", "diagonal", "Emerald target remained visible across the portal plane");
  }

  private synchronized void verify(Course c, String metric, String scene, String check) {
    c.metric(metric, Map.of("frames", samples, "missing", missing, "minimumFraction", minimum));
    if (weakest != null) {
      var frame = new BufferedImage(1824, 1026, BufferedImage.TYPE_INT_RGB);
      frame.setRGB(0, 0, 1824, 1026, weakest, 0, 1824);
      c.save(scene + "-lowest-visibility", frame);
    }
    c.check(samples >= 10 && missing == 0, check);
    if (target == Target.DIAGONAL && samples > 0) {
      double average = totalGreen / samples;
      c.metric("crossingContrast", Map.of("minimum", weakestGreen, "average", average));
      c.check(weakestGreen >= .8 * average, "The emerald wall stays opaque throughout the crossing");
    }
  }
}
