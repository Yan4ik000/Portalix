package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import java.awt.image.BufferedImage;

public final class CarryBlockPixels implements AutoCloseable {
  enum Model { BLOCK, DOUBLE_CHEST, DOOR }

  private static volatile CarryBlockPixels active;
  private final Model model;
  private int longestGap;
  private int[] gapFrame;
  private int samples;
  private int minimum = Integer.MAX_VALUE;
  private int[] weakest;
  private double yaw, turnTime, angularExcess;
  private boolean intermediate;
  private double remaining = Double.POSITIVE_INFINITY;
  private double retreat;

  CarryBlockPixels() {
    this(Model.BLOCK);
  }

  CarryBlockPixels(Model model) {
    this.model = model;
    active = this;
  }

  public static CarryBlockPixels current() {
    return active;
  }

  public void turn(double angle, double time) {
    // Account for skipped frames. A smooth quarter turn peaks at 33.75 degrees per tick.
    double step = Math.abs(angle - yaw);
    angularExcess = Math.max(angularExcess, step - 40 * (time - turnTime));
    intermediate |= angle > 15 && angle < 75;
    yaw = angle;
    turnTime = time;
  }

  boolean turned() {
    return Math.abs(yaw - 90) < .01;
  }

  void verifyTurn(Course c) {
    c.metric("chestTurnAngularExcess", angularExcess);
    c.expect(intermediate && angularExcess < 5, "The chest finishes its turn smoothly against the wall");
  }

  synchronized void slide(double distance) {
    retreat = Math.max(retreat, distance - remaining);
    remaining = distance;
  }

  synchronized void verifySlide(Course c, String name) {
    c.metric(name + "SlideRetreat", retreat);
    c.metric(name + "PlacementGap", remaining);
    c.expect(retreat < .01 && remaining < .01, "The chest slides to its cell without overshooting or snapping");
  }

  // Both dirt and the chest have a warm face against the neutral stone floor.
  // Include the area above the crosshair while the camera tilts down after release.
  public synchronized void inspect(int[] pixels) {
    if (model == Model.DOUBLE_CHEST) inspectJoint(pixels);
    int warm = 0;
    // On a slow connection the camera can level out before the chest leaves the ground.
    int bottom = model == Model.DOUBLE_CHEST ? 880 : 738;
    for (int y = 110; y < bottom; y += 4) {
      for (int x = 592; x < 1232; x += 4) {
        if (x > 856 && x < 968 && y > 425 && y < 601) continue;
        int color = pixels[y * 1824 + x];
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        if (model == Model.DOOR) {
          // The frame stays dark even when the floor is visible through the window.
          if (b < 90 && r > b + 2) warm++;
        } else {
          // The underside is dark. Require stronger saturation in sunlight to exclude tinted stone.
          if (r < 100 ? r > g + 2 && r > b + 2 : r > g + 3 && 3 * r > 4 * b) warm++;
        }
      }
    }
    samples++;
    if (warm < minimum) {
      minimum = warm;
      weakest = pixels;
    }
  }

  // Detect a strip of floor or sky between wooden faces. Ignore the reticle and
  // sample close enough on either side that the metal latch cannot count as a crack.
  private void inspectJoint(int[] pixels) {
    int streak = 0;
    for (int y = 275; y < 770; y++) {
      boolean gap = false;
      for (int x = 605; x < 1219; x++) {
        if (x > 856 && x < 968 && y > 425 && y < 601) continue;
        int i = y * 1824 + x;
        int r = pixels[i] >> 16 & 255, b = pixels[i] & 255;
        if (b >= 65 && b >= r - 6 && wood(pixels[i - 8]) && wood(pixels[i + 8])) {
          gap = true;
          break;
        }
      }
      streak = gap ? streak + 1 : 0;
      if (streak > longestGap) {
        longestGap = streak;
        gapFrame = pixels;
      }
    }
  }

  private static boolean wood(int color) {
    // A sunlit latch can have a large red-blue difference while remaining nearly gray.
    int r = color >> 16 & 255, b = color & 255;
    return r > b + 35 && 3 * r > 5 * b;
  }

  static void checkChest(Course c, BufferedImage frame) {
    // At the hold distance the front face spans both sides of the crosshair.
    // A perfectly aligned overlap can hide a whole half without exposing a gap.
    int cx = frame.getWidth() / 2, cy = frame.getHeight() / 2;
    for (int side : new int[]{-1, 1}) {
      int count = 0;
      for (int y = cy - 48; y < cy + 48; y++) {
        for (int x = 120; x < 220; x++) {
          if (wood(frame.getRGB(cx + side * x, y))) count++;
        }
      }
      c.expect(count > 4800, "Chest extends to the " + (side < 0 ? "left" : "right") + " of the crosshair");
    }
  }

  synchronized void verify(Course c, String name) {
    c.metric(name + "Frames", samples);
    c.metric(name + "MinimumWarmPixels", minimum);
    if (weakest != null && minimum < 240) save(c, name + "-lowest-visibility", weakest);
    c.expect(samples > 1 && minimum >= 240, name + " stayed visible throughout the movement");
    if (model == Model.DOUBLE_CHEST) {
      c.metric(name + "GapHeight", longestGap);
      if (longestGap >= 8) save(c, name + "-gap", gapFrame);
      c.expect(longestGap < 8, "No background visible between the chest halves during pickup, turning and landing");
    }
  }

  private static void save(Course c, String name, int[] pixels) {
    var frame = new BufferedImage(1824, 1026, BufferedImage.TYPE_INT_RGB);
    frame.setRGB(0, 0, 1824, 1026, pixels, 0, 1824);
    c.save(name, frame);
  }

  @Override
  public void close() {
    active = null;
  }
}
