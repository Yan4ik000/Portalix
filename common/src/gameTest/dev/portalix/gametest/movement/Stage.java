package dev.portalix.gametest.movement;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import dev.portalix.gametest.Course;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class Stage {
  static final int Y = 150;
  static final int Z = 8;
  // Keep the aerial courses outside the view of the upward throw in the carry arena.
  static final int X = 648;
  static final int FAR = X + 512;
  static final Vec3 NORTH = new Vec3(0, 0, -1);
  static final Vec3 UP = new Vec3(0, 1, 0);

  private Stage() {}

  static PortalEndpoint wall(int x, int y) {
    return new PortalEndpoint(Level.OVERWORLD, new Vec3(x + .5, y + 1, Z), NORTH, UP, 1, 2);
  }

  static PortalEndpoint horizontal(int x, int y, boolean ceiling, Vec3 up) {
    return new PortalEndpoint(Level.OVERWORLD, new Vec3(x + .5, y, Z), ceiling ? UP.scale(-1) : UP, up, 1, 2);
  }

  static void mount(Level level, PortalEndpoint endpoint) {
    var footprint = PortalSurface.placementFootprint(endpoint);
    for (var pos : footprint.blocks()) {
      level.setBlockAndUpdate(pos, Blocks.QUARTZ_BLOCK.defaultBlockState());
      level.setBlockAndUpdate(pos.relative(footprint.face()), Blocks.AIR.defaultBlockState());
    }
  }

  static void fill(Level level, Block block, int x0, int y0, int z0, int x1, int y1, int z1) {
    var state = block.defaultBlockState();
    for (var pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1))
      level.setBlock(pos, state, Block.UPDATE_CLIENTS);
  }

  static void platform(Level level, int x, int y) {
    fill(level, Blocks.SMOOTH_STONE, x - 5, y - 1, Z - 14, x + 5, y - 1, Z + 2);
    fill(level, Blocks.AIR, x - 5, y, Z - 14, x + 5, y + 3, Z + 2);
  }

  static PortalLink install(Course c, PortalEndpoint entrance, PortalEndpoint exit) {
    return c.readServer(player -> {
      mount(player.level(), entrance);
      mount(player.level(), exit);
      return Portals.pair(player, entrance, exit);
    });
  }

  static void ready(Course c, PortalLink link) {
    c.await("linked portals and traversable exit chunks at " + link.exit().endpoint().center(), 400,
        () -> c.readClient(mc -> PortalTopology.links(mc.level).contains(link) && PortalViewReadiness.checkAndNotifyReady(link)));
  }

  static void reset(Course c, PortalLink link) {
    c.keys();
    c.server(player -> Portals.registry().clear(link.gun()));
    c.await("portal removal", 100, () -> c.readClient(mc ->
        PortalTopology.links(mc.level).stream().noneMatch(other -> other.gun().equals(link.gun()))));
  }

  static void measure(Course c, String id, String title, Runnable test) {
    c.label(title);
    c.startTiming(id);
    try (Timing timing = c::stopTiming) {
      test.run();
    } finally {
      c.keys();
    }
  }

  private interface Timing extends AutoCloseable {
    @Override void close();
  }

  static Crossing crossed(Course c, PortalLink link, int timeout) {
    c.await("client crossing " + link.entrance().endpoint().center(), timeout, () -> c.readClient(mc -> {
      var last = EntityPortalState.of(mc.player).lastCrossing();
      return last != null && last.link().equals(link);
    }));
    return c.readClient(mc -> EntityPortalState.of(mc.player).lastCrossing());
  }

  static void confirmed(Course c, PortalLink link) {
    c.await("server accepted crossing at " + link.exit().endpoint().center(), 60, () -> c.readServer(player -> {
      var last = EntityPortalState.of(player).lastCrossing();
      return last != null && last.link().equals(link);
    }));
  }

  static void launch(Course c, Vec3 motion) {
    c.server(player -> player.setDeltaMovement(motion));
    c.client(mc -> mc.player.setDeltaMovement(motion));
  }
}
