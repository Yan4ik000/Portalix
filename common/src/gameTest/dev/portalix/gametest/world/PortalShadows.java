package dev.portalix.gametest.world;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.gametest.Course;
import java.awt.image.BufferedImage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class PortalShadows {
  private static final float PITCH = 24;
  private static final Vec3 BESIDE = new Vec3(Arena.IN + 1.5, 80, 4.5);
  private static final Vec3 BEYOND = new Vec3(Arena.OUT, 80, -1.5);

  private PortalShadows() {}

  public static void check(Course c) {
    c.label("Shadows beside and through the portal");
    boolean entityShadows = c.readClient(mc -> mc.options.entityShadows().get());
    try (var arena = new Arena(c, false)) {
      c.server(p -> {
        var server = p.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
            "time set noon");
        Arena.fill(p.level(), 20, 79, -8, 34, 79, 7, Blocks.QUARTZ_BLOCK);
        Arena.fill(p.level(), 30, 79, -4, 30, 79, -4, Blocks.EMERALD_BLOCK);
      });
      arena.pillars();
      c.teleport(Arena.IN, 80, 3, 0, PITCH);
      arena.openPair();

      boolean projected = c.readClient(mc -> !IrisShaders.vanillaEntityShadows());
      c.metric("shadowSource", projected ? "terrain" : "entity");
      if (!projected) {
        c.client(mc -> mc.options.entityShadows().set(false));
        // Lift the casters clear of their shadows so their bodies cannot obscure the samples.
        for (var at : new Vec3[] {BESIDE, BEYOND})
          arena.spawn("pig", at.add(0, .8, 0), mob -> mob.setNoGravity(true));
      }
      double eye = c.readClient(mc -> mc.player.getEyeY() - 80);
      var local = new Patch(BESIDE.x - Arena.IN, BESIDE.z - 3, eye);
      var remote = new Patch(0, Arena.FRONT.z - 3 + BEYOND.z - Arena.BACK.z, eye);
      var marker = new Patch(0, 2.5, eye);
      var control = new Patch(Arena.IN - BESIDE.x, BESIDE.z - 3, eye);
      c.await("Sunlit quartz beside and through the portal", 120, () -> {
        var frame = c.frame();
        return marker.emerald(frame) && local.light(frame) > 125 && remote.light(frame) > 125 && control.light(frame) > 125;
      });
      var lit = c.frame();
      c.save("shadow-lit", lit);
      if (projected) {
        // Complementary Medium casts terrain shadows but disables mob shadows. Keep the
        // casters outside the image and the vertical skylight column above each receiver open.
        c.server(p -> {
          for (var at : new Vec3[] {BESIDE, BEYOND}) {
            int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
            for (int offset : new int[] {-4, 4})
              Arena.fill(p.level(), x - 1, 85, z + offset - 1, x + 1, 85, z + offset + 1, Blocks.STONE);
          }
        });
      } else {
        c.client(mc -> mc.options.entityShadows().set(true));
      }
      c.await("Both floor patches darken while the opposite side stays lit", 120, () -> {
        var shaded = c.frame();
        int drift = Math.max(0, control.light(lit) - control.light(shaded));
        return marker.emerald(shaded) && local.light(lit) - local.light(shaded) > drift + 12
            && remote.light(lit) - remote.light(shaded) > drift + 12;
      });
      var shaded = c.frame();
      c.save("shadow-cast", shaded);
      c.metric("shadowBeside", local.light(lit) - local.light(shaded));
      c.metric("shadowThrough", remote.light(lit) - remote.light(shaded));
      c.metric("shadowControl", control.light(lit) - control.light(shaded));
    } finally {
      c.client(mc -> mc.options.entityShadows().set(entityShadows));
    }
  }

  // At yaw zero the camera faces +Z. This pair translates the view without rotating it.
  private record Patch(double left, double forward, double eye) {
    boolean emerald(BufferedImage image) {
      return light(image) > channel(image, 16) + 25;
    }

    int light(BufferedImage image) {
      return channel(image, 8);
    }

    int channel(BufferedImage image, int shift) {
      double pitch = Math.toRadians(PITCH);
      double depth = forward * Math.cos(pitch) + eye * Math.sin(pitch);
      double scale = image.getHeight() * .5 / depth;
      int x = (int) Math.round(image.getWidth() * .5 - scale * left);
      int y = (int) Math.round(image.getHeight() * .5 + scale * (eye * Math.cos(pitch) - forward * Math.sin(pitch)));
      int total = 0;
      for (int j = y - 10; j <= y + 10; j++)
        for (int i = x - 10; i <= x + 10; i++)
          total += image.getRGB(i, j) >> shift & 255;
      return total / (21 * 21);
    }
  }
}
