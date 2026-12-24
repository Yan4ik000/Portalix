package dev.portalix.gametest.gun;

import dev.portalix.gametest.Course;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

/** All measurements are in framebuffer pixels, independent of the GUI scale. */
final class GunPixels {
  private GunPixels() {}

  static boolean platformVisible(BufferedImage frame) {
    // At zero pitch the horizon is in the middle. Sample the floor below it,
    // away from the hand, crosshair and hotbar, after the chunk mesh has arrived.
    int matches = 0;
    for (int y = 740; y <= 880; y += 20) {
      for (int x = 420; x <= 840; x += 20) {
        int rgb = frame.getRGB(x, y);
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        if (g > 40 && Math.abs(r - b) < 45 && Math.abs(g - b) < 35) matches++;
      }
    }
    return matches > 120;
  }

  static Rectangle hand(BufferedImage frame) {
    int w = frame.getWidth(), h = frame.getHeight();
    return new Rectangle(w / 2 + 50, h / 3, w / 2 - 50, h - h / 3 - 72);
  }

  static int changedHand(BufferedImage before, BufferedImage after) {
    return changes(before, after, hand(before));
  }

  static int changes(BufferedImage before, BufferedImage after, Rectangle area) {
    int different = 0;
    for (int y = area.y; y < area.y + area.height; y++)
      for (int x = area.x; x < area.x + area.width; x++)
        if (difference(before.getRGB(x, y), after.getRGB(x, y)) > 40) different++;
    return different;
  }

  private static int difference(int a, int b) {
    return Math.max(Math.abs((a & 255) - (b & 255)),
        Math.max(Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a >> 16 & 255) - (b >> 16 & 255))));
  }

  static boolean brightLane(BufferedImage frame) {
    // Sample the floor along the path of the shot once the chunk meshes and lighting have updated.
    int x = frame.getWidth() / 2, y = frame.getHeight() / 2;
    for (int offset = 30; offset <= 120; offset += 15) {
      int rgb = frame.getRGB(x + offset, y + offset);
      if ((rgb >> 8 & 255) < 120) return false;
    }
    return true;
  }

  // The projected muzzle is .35 blocks right and .36 blocks below the crosshair. A diagonal
  // streak must stand out against changes in the same scanline on either side of its path.
  static int beamRows(BufferedImage before, BufferedImage shot) {
    int rows = 0;
    for (int offset = 12; offset < 160; offset++) {
      int x = shot.getWidth() / 2 + Math.round(offset * .35f / .36f);
      int y = shot.getHeight() / 2 + offset;
      int streak = 0, background = 0;
      for (int dx = -20; dx <= 20; dx++) {
        int delta = difference(before.getRGB(x + dx, y), shot.getRGB(x + dx, y));
        if (Math.abs(dx) <= 6) streak = Math.max(streak, delta);
        else if (Math.abs(dx) >= 14) background = Math.max(background, delta);
      }
      if (streak > background + 16) rows++;
    }
    return rows;
  }

  static int sparks(BufferedImage before, BufferedImage hit) {
    int count = 0;
    for (int dy = -20; dy <= 20; dy++) {
      for (int dx = -20; dx <= 20; dx++) {
        // Exclude the incoming beam so it cannot make a missing impact look successful.
        if (dx >= 0 && dy >= 0 && Math.abs(dx - dy) <= 5) continue;
        int x = hit.getWidth() / 2 + dx, y = hit.getHeight() / 2 + dy;
        if (difference(before.getRGB(x, y), hit.getRGB(x, y)) > 12) count++;
      }
    }
    return count;
  }

  static boolean blackCenter(BufferedImage surface, int offset) {
    int dark = 0;
    for (int dy = -16; dy < 16; dy++)
      for (int dx = -16; dx < 16; dx++)
        if (difference(surface.getRGB(surface.getWidth() / 2 + offset + dx,
            surface.getHeight() / 2 + dy), 0) < 30) dark++;
    return dark >= 950;
  }

  static void model(Course c, String name, BufferedImage before, BufferedImage image, Rectangle area) {
    BufferedImage crop = image.getSubimage(area.x, area.y, area.width, area.height);
    c.save(name, crop);
    int magenta = 0, light = 0;
    for (int y = 0; y < crop.getHeight(); y++) {
      for (int x = 0; x < crop.getWidth(); x++) {
        int rgb = crop.getRGB(x, y);
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        if (r > 220 && g < 24 && b > 220) magenta++;
        if (Math.max(r, Math.max(g, b)) > 56
            && difference(rgb, before.getRGB(x + area.x, y + area.y)) > 25) light++;
      }
    }
    c.check(magenta < area.width * area.height / 100, name + " has no missing texture");
    c.check(light > area.width * area.height / 300, name + " contains lit geometry");
  }

  static Rectangle bounds(BufferedImage background, BufferedImage image, Rectangle area) {
    // Reject isolated shader noise. A real object changes many pixels on each axis.
    int[] columns = new int[area.width];
    int[] rows = new int[area.height];
    for (int y = 0; y < area.height; y++) {
      for (int x = 0; x < area.width; x++) {
        int u = area.x + x, v = area.y + y;
        if (difference(background.getRGB(u, v), image.getRGB(u, v)) > 45) {
          columns[x]++;
          rows[y]++;
        }
      }
    }
    int left = edge(columns, 1), right = edge(columns, -1);
    int top = edge(rows, 1), bottom = edge(rows, -1);
    return new Rectangle(area.x + left, area.y + top, right - left + 1, bottom - top + 1);
  }

  private static int edge(int[] counts, int step) {
    for (int i = step > 0 ? 0 : counts.length - 1; i >= 0 && i < counts.length; i += step)
      if (counts[i] >= 5) return i;
    throw new AssertionError("No coherent gun silhouette against the empty platform");
  }

  static Rectangle padded(Rectangle bounds, int width, int height, BufferedImage frame) {
    return new Rectangle(
        Math.clamp(bounds.x + (bounds.width - width) / 2, 0, frame.getWidth() - width),
        Math.clamp(bounds.y + (bounds.height - height) / 2, 0, frame.getHeight() - height), width, height);
  }
}
