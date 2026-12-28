package dev.portalix.gametest.movement;

import static dev.portalix.gametest.movement.Stage.*;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.world.Spawns;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.PortalPassagePose;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class Traversal {
  private Traversal() {}

  // Keep the exit outside the primary view so its visibility tree cannot
  // accidentally supply the portal's entities and block entities.
  private static final int EXIT = X + 384;

  static void walk(Course c) {
    c.server(player -> {
      var level = player.level();
      platform(level, X, Y);
      platform(level, EXIT, Y);
      fill(level, Blocks.OAK_PLANKS, X - 5, Y - 1, Z - 14, X + 5, Y - 1, Z + 2);
      level.setBlockAndUpdate(new BlockPos(X + 2, Y, Z - 1), Blocks.CRAFTING_TABLE.defaultBlockState());
      fill(level, Blocks.SMOOTH_STONE, EXIT - 5, Y, Z - 9, EXIT + 5, Y + 3, Z - 9);
      fill(level, Blocks.EMERALD_BLOCK, EXIT - 6, Y, Z - 5, EXIT - 3, Y + 2, Z - 5);
      fill(level, Blocks.LAPIS_BLOCK, EXIT - 2, Y, Z - 5, EXIT - 2, Y + 1, Z - 5);
      panel(level, Blocks.EMERALD_BLOCK);
    });
    c.teleport(X + .5, Y, Z - 1.8, -45, 0);
    var link = install(c, wall(X, Y), wall(EXIT, Y));
    try {
      ready(c, link);
      measure(c, "diagonal", "Crouched diagonal traversal", () -> {
        var trace = new CameraTrace(c, link);
        var target = TraversalPixels.crossing();
        try (trace; target) {
          cycles(c, link, false);
        }
        trace.report("diagonal");
        trace.smoothWalking();
        target.verify(c);
      });

      c.teleport(X + .5, Y, Z - 2, 0, 0);
      // Aim along the ray to the remote panel. Aiming at the nearer opening instead
      // sends the same ray into the floor below the panel at this eye height.
      var panel = new BlockPos(EXIT, Y + 1, Z - 5);
      c.aim(link.transform().inversePoint(Vec3.atCenterOf(panel)), 5);
      c.server(player -> {
        var level = player.level();
        fill(level, Blocks.GLASS, EXIT - 1, Y, Z - 4, EXIT + 1, Y + 2, Z - 4);
        // Keep one water column entirely behind glass and outside the central color sample.
        fill(level, Blocks.GLASS, EXIT + 1, Y, Z - 6, EXIT + 1, Y + 2, Z - 6);
        fill(level, Blocks.GLASS, EXIT + 2, Y, Z - 5, EXIT + 2, Y + 2, Z - 5);
        fill(level, Blocks.WATER, EXIT + 1, Y, Z - 5, EXIT + 1, Y + 1, Z - 5);
      });
      c.await("glass installed in client world", 100, () -> c.readClient(mc ->
          mc.level.getBlockState(new BlockPos(EXIT, Y, Z - 4)).is(Blocks.GLASS)));
      measure(c, "glass", "Block updates behind glass", () -> {
        var green = image(c, true);
        c.save("glass-before", green);
        c.ticks(10);
        c.server(player -> panel(player.level(), Blocks.REDSTONE_BLOCK));
        var red = image(c, false);
        c.save("glass-after", red);
        c.ticks(12);
      });
      entities(c, link);
      nested(c, link);
    } finally {
      reset(c, link);
    }
    occludedExit(c);
    lowLedge(c);
  }

  private static void occludedExit(Course c) {
    // Both rooms must be within occlusion range, with no direct line of sight.
    int exit = X + 16;
    c.teleport(X + .5, Y, Z - 2, 0, 0);
    c.server(p -> {
      var level = p.level();
      platform(level, exit, Y);
      fill(level, Blocks.STONE, X + 8, Y - 2, Z - 8, X + 8, Y + 5, Z + 3);
      fill(level, Blocks.EMERALD_BLOCK, exit - 2, Y, Z - 6, exit + 2, Y + 3, Z - 6);
      level.setBlockAndUpdate(new BlockPos(exit, Y, Z - 4), Blocks.HOPPER.defaultBlockState());
      level.setBlockAndUpdate(new BlockPos(exit, Y + 1, Z - 4), Blocks.ENDER_CHEST.defaultBlockState());
    });
    var link = install(c, wall(X, Y), wall(exit, Y));
    try {
      ready(c, link);
      measure(c, "occluded", "Cross into a room hidden behind a wall", () -> {
        c.keys("forward", "shift");
        c.await("Reached the opening", 55, () -> c.readClient(mc -> mc.player.getZ() > Z - .28));
        c.keys("shift");
        c.save("occluded-before", c.frame());
        TraversalPixels.trackExit(c, () -> {
          c.keys("forward", "shift");
          crossed(c, link, 30);
          c.keys("shift");
          confirmed(c, link);
          c.ticks(8);
          c.keys("back", "shift");
          crossed(c, link.inverse(), 30);
          c.keys("shift");
          confirmed(c, link.inverse());
        });
      });
    } finally {
      reset(c, link);
      c.server(p -> {
        fill(p.level(), Blocks.AIR, X + 8, Y - 2, Z - 8, X + 8, Y + 5, Z + 3);
        fill(p.level(), Blocks.AIR, exit - 5, Y - 1, Z - 14, exit + 5, Y + 3, Z + 2);
      });
    }
  }

  private static void lowLedge(Course c) {
    int edge = Z - 8;
    c.label("Sneak to a ledge under a low ceiling after clearing the portal");
    try {
      c.server(p -> fill(p.level(), Blocks.OAK_PLANKS, X - 1, Y + 1, edge - 3, X + 1, Y + 1, edge - 1));
      c.await("Raised walkway loaded", 60, () -> c.readClient(mc ->
          mc.level.getBlockState(new BlockPos(X, Y + 1, edge - 2)).is(Blocks.OAK_PLANKS)));
      c.teleport(X + .5, Y + 2, edge - 1.5, 0, 30);
      c.keys("shift");
      c.await("Sneaking on the walkway", 40, () -> c.readClient(mc ->
          mc.player.onGround() && mc.player.isShiftKeyDown()));
      // Start after the exit. The ceiling keeps the passage pose without any nearby aperture.
      c.server(p -> {
        PortalPassagePose.set(p, true);
        fill(p.level(), Blocks.GLASS, X - 1, Y + 3, edge - 3, X + 1, Y + 3, edge + 1);
      });
      c.client(mc -> PortalPassagePose.set(mc.player, true));
      c.await("Player fits below the glass", 40, () -> c.readClient(mc ->
          mc.level.getBlockState(new BlockPos(X, Y + 3, edge - 2)).is(Blocks.GLASS)
              && mc.player.getBbHeight() < 1) && c.readServer(p -> p.getBbHeight() < 1));
      c.keys("shift", "forward");
      c.await("Reached the edge", 60, () -> c.readClient(mc -> mc.player.getZ() >= edge));
      c.ticks(12);
      c.check(c.readClient(mc -> mc.player.onGround() && Math.abs(mc.player.getY() - (Y + 2)) < .01)
              && c.readServer(p -> p.onGround() && Math.abs(p.getY() - (Y + 2)) < .01 && p.getZ() >= edge),
          "Sneaking keeps the player on the ledge on both sides");
      c.keys("forward");
      c.await("Releasing sneak lets the player step off", 40, () ->
          c.readClient(mc -> mc.player.onGround() && Math.abs(mc.player.getY() - Y) < .01)
              && c.readServer(p -> p.onGround() && Math.abs(p.getY() - Y) < .01));
    } finally {
      c.keys();
      c.server(p -> {
        fill(p.level(), Blocks.AIR, X - 1, Y + 3, edge - 3, X + 1, Y + 3, edge + 1);
        fill(p.level(), Blocks.AIR, X - 1, Y + 1, edge - 3, X + 1, Y + 1, edge - 1);
        PortalPassagePose.set(p, false);
      });
      c.client(mc -> PortalPassagePose.set(mc.player, false));
    }
  }

  private static void nested(Course c, PortalLink first) {
    c.teleport(X + .5, Y, Z - .6, 0, 0);
    int target = EXIT + 16;
    var entrance = new PortalEndpoint(Level.OVERWORLD, new Vec3(EXIT + .5, Y + 1, Z - 3),
        NORTH.scale(-1), UP, 1, 2);
    var exit = wall(target, Y);
    var nested = c.readServer(player -> {
      var level = player.level();
      platform(level, target, Y);
      mount(level, entrance);
      mount(level, exit);
      fill(level, Blocks.EMERALD_BLOCK, target - 1, Y, Z - 4, target + 1, Y + 2, Z - 4);
      return Portals.pair(player, UUID.randomUUID(), c.variant(), entrance, exit);
    });
    try {
      measure(c, "nested", "Occluding and revealing both portals", () -> {
        c.save("nested-open", image(c, true));
        TraversalPixels.trackNested(c, () -> c.motion(20, t -> {
          double sway = Math.sin(2 * Math.PI * t);
          return new Course.Pose(4 * sway, 0, new Vec3(X + .5 + .18 * sway, Y, Z - .6));
        }));
        c.teleport(X + .5, Y, Z - 3.5, 0, 0);
        c.aim(first.transform().inversePoint(entrance.center()), 4);
        image(c, true);
        // Keep the wall and the entrance in the same visible terrain section.
        c.server(player -> fill(player.level(), Blocks.REDSTONE_BLOCK, X - 1, Y, Z - 2, X + 1, Y + 2, Z - 2));
        try {
          image(c, false);
          c.await("First view culled", 120, () -> c.readClient(mc ->
              PortalSceneManager.portalImage(first.entrance().endpoint()) == null));
        } finally {
          c.server(player -> fill(player.level(), Blocks.AIR, X - 1, Y, Z - 2, X + 1, Y + 2, Z - 2));
        }
        image(c, true);
        c.teleport(X + .5, Y, Z - .6, 0, 0);
        c.server(player -> fill(player.level(), Blocks.REDSTONE_BLOCK, EXIT - 1, Y, Z - 2, EXIT + 1, Y + 2, Z - 2));
        c.save("nested-wall", image(c, false));
        c.await("Second view culled", 120, () -> c.readClient(mc -> !PortalSceneManager.hasRenderedView(nested)));
        c.ticks(8);
        c.server(player -> fill(player.level(), Blocks.AIR, EXIT - 1, Y, Z - 2, EXIT + 1, Y + 2, Z - 2));
        c.save("nested-revealed", image(c, true));
        c.ticks(8);
        c.server(player -> fill(player.level(), Blocks.REDSTONE_BLOCK, target - 1, Y, Z - 4, target + 1, Y + 2, Z - 4));
        c.save("nested-updated", image(c, false));
        c.ticks(8);
      });
    } finally {
      reset(c, nested);
    }
  }

  private static void entities(Course c, PortalLink link) {
    var ids = new ArrayList<Integer>();
    try {
      c.server(p -> {
        var level = (ServerLevel) p.level();
        level.setBlockAndUpdate(new BlockPos(EXIT + 2, Y, Z - 3), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(EXIT + 1, Y, Z - 3), Blocks.RAIL.defaultBlockState());
        for (String type : List.of("cow", "pig", "minecart")) {
          var entity = Spawns.create(type, level);
          if (entity instanceof Mob animal) {
            animal.setNoAi(true);
            animal.setPersistenceRequired();
            animal.setPos(EXIT + (type.equals("cow") ? -1.45 : -.2), Y, Z - 2.45);
          } else {
            entity.setPos(EXIT + 1.5, Y + .0625, Z - 2.5);
          }
          if (!level.addFreshEntity(entity)) throw new AssertionError("Could not spawn " + type);
          ids.add(entity.getId());
        }
      });
      c.await("Animals and cart tracked", 100, () -> c.readClient(mc ->
          ids.stream().allMatch(id -> mc.level.getEntity(id) != null)));
      measure(c, "entities", "Animals and minecart through the portal", () -> {
        c.look(0, 11, 8);
        c.keys("forward", "shift");
        c.await("Reached the opening", 55, () -> c.readClient(mc -> mc.player.getZ() > Z - .28));
        c.keys("shift");
        c.await("Animals and minecart rendered through the portal", 50, () -> c.readClient(mc ->
            ids.stream().allMatch(id -> PortalEntityScenes.visibleThroughPortal(mc.level.getEntity(id)))));
        checkChest(c, "entities-before");
        c.keys("forward", "shift");
        crossed(c, link, 30);
        confirmed(c, link);
        c.keys("shift");
        c.check(c.readClient(mc -> ids.stream().allMatch(id -> {
          var entity = mc.level.getEntity(id);
          return entity != null && entity.isAlive() && entity.distanceTo(mc.player) < 4;
        })), "The same animals and minecart remain beside the exit");
        c.ticks(12);
        checkChest(c, "entities-after");
        c.keys("back", "shift");
        crossed(c, link.inverse(), 30);
        confirmed(c, link.inverse());
        c.ticks(12);
      });
    } finally {
      c.server(p -> {
        for (int id : ids) {
          var entity = p.level().getEntity(id);
          if (entity != null) entity.discard();
        }
      });
    }
  }

  // The chest is the only warm-coloured surface to the right of the minecart.
  // Unlike the animals, it comes from the visible sections' block entity list.
  private static void checkChest(Course c, String name) {
    var image = c.frame();
    c.save(name, image);
    int width = image.getWidth(), height = image.getHeight();
    int match = 0, total = 0;
    for (int y = height / 2; y < height * .63; y += 3) {
      for (int x = (int) (width * .69); x < width * .81; x += 3) {
        int pixel = image.getRGB(x, y);
        int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
        if (r > g + 25 && r > b + 60) match++;
        total++;
      }
    }
    c.metric(name + "Chest", (double) match / total);
    c.expect(match > total * .15, "Chest visible beside the minecart in " + name);
  }

  private static void panel(Level level, Block block) {
    fill(level, block, EXIT - 1, Y, Z - 5, EXIT, Y + 2, Z - 5);
  }

  // The panel covers the centre behind the aperture. Sample away from the crosshair and rim.
  private static BufferedImage image(Course c, boolean green) {
    var result = new BufferedImage[1];
    c.await("visible " + (green ? "emerald" : "redstone") + " panel through portal", 120, () -> {
      var frame = c.frame();
      int cx = frame.getWidth() / 2, cy = frame.getHeight() / 2;
      int radius = frame.getHeight() / 20, match = 0, total = 0;
      for (int y = -radius; y <= radius; y += 2) {
        for (int x = -radius; x <= radius; x += 2) {
          if (Math.abs(x) < 12 && Math.abs(y) < 12) continue;
          int pixel = frame.getRGB(cx + x, cy + y);
          int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
          if (green ? g > r + 20 && g > b + 5 : r > Math.max(g, b) + 20) match++;
          total++;
        }
      }
      result[0] = frame;
      return match > total * .35;
    });
    return result[0];
  }

  static void body(Course c) {
    c.server(player -> platform(player.level(), X, Y));
    c.teleport(X + .5, Y, Z - 1.15, -90, 24);
    var link = install(c, wall(X, Y), wall(X + 1, Y));
    try {
      ready(c, link);
      measure(c, "body", "First-person model continuity", () -> {
        var trace = new CameraTrace(c, link);
        try (trace) {
          cycles(c, link, true);
        }
        trace.report("body");
        trace.body();
        trace.smoothWalking();
      });
    } finally {
      reset(c, link);
    }
    facingPairs(c);
  }

  private static void facingPairs(Course c) {
    c.label("Player protruding from a second portal pair");
    c.teleport(X + .5, Y, Z - .5, 0, 15);
    var front = wall(X, Y);
    var south = NORTH.scale(-1);
    var view = install(c, front,
        new PortalEndpoint(Level.OVERWORLD, front.center().add(0, 0, 1), south, UP, 1, 2));
    try {
      var back = new PortalEndpoint(Level.OVERWORLD, front.center().add(0, 0, -1), south, UP, 1, 2);
      var opposite = new PortalEndpoint(Level.OVERWORLD, front.center().add(0, 0, 2), NORTH, UP, 1, 2);
      var crossing = c.readServer(player -> {
        mount(player.level(), back);
        mount(player.level(), opposite);
        return Portals.pair(player, UUID.randomUUID(), c.variant(), back, opposite);
      });
      try {
        ready(c, view);
        ready(c, crossing);
        c.await("Facing portals open", 120, () -> c.readClient(mc ->
            PortalixClient.portals().apertureScale(view) == 1
                && PortalixClient.portals().apertureScale(crossing.inverse()) == 1));
        c.motion(16, t -> new Course.Pose(0, 15, new Vec3(X + .5, Y, Z - .5 - .4 * t)));
        c.await("Player straddles the rear portal", 40, () -> c.readClient(mc ->
            mc.player.getBoundingBox().minZ < Z - 1 && mc.player.getZ() > Z - 1));
        try (var trace = new CameraTrace(c, crossing)) {
          c.await("Player replica visible through the other pair", 120, () -> trace.replicaVisibleThrough(view));
          c.photo("facing-pairs");
        }
      } finally {
        reset(c, crossing);
      }
    } finally {
      reset(c, view);
    }
  }

  private static void cycles(Course c, PortalLink link, boolean sideways) {
    for (int i = 0; i < 10; i++) {
      boolean forward = i % 2 == 0;
      PortalLink route = forward ? link : link.inverse();
      if (sideways) c.keys("shift", forward ? "right" : "left");
      else if (forward) c.keys("shift", "forward", "right");
      else c.keys("shift", "back", "left");
      var event = crossed(c, route, 70);
      c.await("clear aperture", 30, () -> c.readClient(mc -> mc.player.getZ() < Z - .45));
      c.keys("shift");
      confirmed(c, route);
      c.check(event.velocity().dot(NORTH) > 0, "Positive exit velocity on pass " + (i + 1));
      c.check(c.readServer(p -> Math.abs(p.getX() - route.exit().endpoint().center().x) < .35),
          "Server accepted pass " + (i + 1));
    }
  }
}
