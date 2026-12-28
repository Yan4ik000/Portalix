package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import java.awt.image.BufferedImage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class PortalRain {
  private PortalRain() {}

  public static void check(Course c) {
    c.label("Rain beyond a sheltered portal");
    float rain = c.readClient(mc -> mc.level.getRainLevel(1));
    try (var arena = new Arena(c, false)) {
      c.server(p -> {
        Arena.fill(p.level(), 19, 83, -2, 27, 83, 6, Blocks.STONE);
        Arena.fill(p.level(), 19, 80, 5, 27, 82, 5, Blocks.OBSIDIAN);
        Arena.fill(p.level(), 27, 80, 2, 33, 83, 2, Blocks.OBSIDIAN);
        Arena.fill(p.level(), 29, 80, 2, 31, 80, 2, Blocks.EMERALD_BLOCK);
      });
      arena.pillars();
      c.teleport(Arena.IN, 80, 2.5, 0, 0);
      c.client(mc -> mc.level.setRainLevel(0));
      arena.openPair();
      c.await("Emerald wall visible through the portal", 100, () -> emerald(c.frame()));
      c.startTiming("rain");
      try {
        c.photo("rain-clear");
        c.ticks(6);
        c.client(mc -> mc.level.setRainLevel(1));
        c.await("Rain falls at the exit but not under the roof", 60, () -> c.readClient(mc ->
            mc.level.isRainingAt(new BlockPos(30, 80, -2))
                && !mc.level.isRainingAt(mc.player.blockPosition())));
        c.ticks(8);
        var first = c.frame();
        c.save("rain-shower", first);
        int remote = 0, local = 0;
        for (int i = 0; i < 4; i++) {
          c.ticks(3);
          var next = c.frame();
          remote += movingPixels(first, next, 0);
          local += movingPixels(first, next, 220);
          first = next;
        }
        c.metric("rainThrough", remote);
        c.metric("rainBeside", local);
        c.expect(remote > local + 100, "Rain moves inside the portal against a sheltered wall");
      } finally {
        c.stopTiming();
      }
    } finally {
      c.client(mc -> mc.level.setRainLevel(rain));
    }
  }

  private static boolean emerald(BufferedImage image) {
    int green = 0;
    for (int x = image.getWidth() / 2 - 40; x < image.getWidth() / 2 + 40; x++) {
      int color = image.getRGB(x, image.getHeight() / 2 + 65);
      int g = color >> 8 & 255;
      if (g > (color >> 16 & 255) + 25 && g > (color & 255)) green++;
    }
    return green > 50;
  }

  // Both patches avoid the moving rim, crosshair, hand and captions at the test FOV.
  private static int movingPixels(BufferedImage before, BufferedImage after, int offset) {
    int x0 = before.getWidth() / 2 + offset - 54;
    int y0 = before.getHeight() / 2 + 24;
    int count = 0;
    // A shower changes the whole scene's exposure. Drops and splashes also change the
    // local contrast across the wall and floor, even with a shader pack's faint rain.
    for (int y = y0; y < y0 + 168; y++)
      for (int x = x0; x < x0 + 104; x++)
        if (Math.abs(contrast(before, x, y) - contrast(after, x, y)) > 8) count++;
    return count;
  }

  private static int contrast(BufferedImage image, int x, int y) {
    return (image.getRGB(x, y) & 255) - (image.getRGB(x + 4, y) & 255);
  }
}
