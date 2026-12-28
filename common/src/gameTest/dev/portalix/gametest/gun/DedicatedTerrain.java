package dev.portalix.gametest.gun;

import static dev.portalix.network.gun.GunCommand.RESET;

import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.gametest.Course;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

public final class DedicatedTerrain {
  private static final int EXIT_X = 440;
  private static final int RADIUS = Integer.getInteger("portalix.serverRadius", 12);
  private static final ChunkPos EXIT = new ChunkPos(EXIT_X >> 4, 0);
  private static final BlockPos MARKER = new BlockPos(EXIT_X - 7, 65, -2);

  // The client thread observes the handoff from the portal view to the player's own view.
  private static DedicatedTerrain crossing;
  private final Course course;
  private final Set<ChunkPos> dropped = new HashSet<>();
  private int minRadius = RADIUS, maxRadius = RADIUS;
  private long crossed, reset, loadedAt;
  private int missingAtReset;
  private boolean corePresent;

  private DedicatedTerrain(Course course) {
    this.course = course;
  }

  static void run(Course c, GunProbe probe, UUID gun) {
    c.label("Distant portal view");
    c.check(c.readClient(mc -> mc.options.renderDistance().get() == 32
        && mc.options.getEffectiveRenderDistance() == RADIUS), "Server view distance " + RADIUS + ", client requests 32");
    var feet = c.readClient(mc -> mc.player.position());
    var origin = c.readClient(mc -> mc.player.blockPosition());
    boolean overlap = RADIUS == 32;
    if (overlap) {
      c.await("Primary view reaches the distant landmark", 2400, () -> c.readClient(mc ->
          loaded(mc.level, MARKER) && mc.level.getBlockState(MARKER).is(Blocks.GOLD_BLOCK)));
    } else {
      c.check(c.readClient(mc -> !loaded(mc.level, MARKER)), "Distant landmark outside the primary view");
    }
    c.startTiming("remote-shots");
    try {
      link(c, probe, gun, "preview");
      c.photo("remote");
      c.mark("close");
      c.command(RESET);
      ConnectionScene.checkClosed(c, gun, feet);
      // Keep the camera on the aperture while the closing particles disperse.
      c.ticks(20);
    } finally {
      c.stopTiming();
    }
    if (overlap) {
      c.check(c.readClient(mc -> loaded(mc.level, MARKER)), "Closing the portal preserves the primary view");
    } else {
      c.await("Released distant column after closing the portals", 240, () ->
          c.readClient(mc -> !loaded(mc.level, MARKER)));
    }

    var arrival = new DedicatedTerrain(c);
    c.startTiming("remote-crossing");
    try {
      c.client(mc -> crossing = arrival);
      link(c, probe, gun, "crossing");
      var landing = ConnectionScene.walkToPlate(c, gun, p -> p.x > EXIT_X - 8 && p.x < EXIT_X - 2.5, 90, "remote-exit");
      ConnectionScene.checkClosed(c, gun, landing);
      c.await("Local terrain finished loading around the exit", 2400, () -> c.readClient(mc ->
          arrival.loadedAt != 0 && mc.level.getBlockState(MARKER).is(Blocks.GOLD_BLOCK)));
      c.metric("exitLoadedAfterResetMs", TimeUnit.NANOSECONDS.toMillis(arrival.loadedAt - arrival.reset));
      if (overlap) {
        c.check(c.readClient(mc -> loaded(mc.level, origin)), "Original column retained in the overlapping view");
      } else {
        c.await("Original column released", 240, () -> c.readClient(mc -> !loaded(mc.level, origin)));
      }
    } finally {
      c.client(mc -> crossing = null);
      c.stopTiming();
      if (arrival.reset != 0) {
        c.metric("exitMissingAtReset", arrival.missingAtReset);
        c.metric("exitResetMs", TimeUnit.NANOSECONDS.toMillis(arrival.reset - arrival.crossed));
      }
      c.metric("exitColumnsDropped", arrival.dropped.size());
      c.metric("minServerRadius", arrival.minRadius);
      c.metric("maxServerRadius", arrival.maxRadius);
    }
    c.check(arrival.corePresent, "Exit core present at immediate reset");
    c.expect(arrival.dropped.isEmpty(), "Exit terrain preserved, dropped " + arrival.dropped.size()
        + " columns " + arrival.dropped.stream().limit(5).toList());
    c.check(arrival.minRadius == RADIUS && arrival.maxRadius == RADIUS
        && c.readClient(mc -> mc.options.getEffectiveRenderDistance() == RADIUS),
        "Server view distance remains at " + RADIUS + " throughout the crossing");
  }

  public static void tick(Minecraft mc) {
    var view = crossing;
    if (view == null || mc.player == null || mc.level == null) return;
    radius(mc.options.getEffectiveRenderDistance());
    if (view.reset != 0) {
      if (view.loadedAt == 0 && missingColumns(mc.level) == 0) view.loadedAt = System.nanoTime();
      return;
    }
    if (mc.player.getX() < EXIT_X - 8) return;
    if (view.crossed == 0) view.crossed = System.nanoTime();
    // Both endpoints reject RESET during the crossing cooldown. The server processes
    // the movement packet on its next tick, so allow one tick for that boundary.
    if (EntityPortalState.of(mc.player).crossedWithin(GunFireTiming.RESET_CROSSING_COOLDOWN_NANOS
        + TimeUnit.MILLISECONDS.toNanos(50))) return;
    view.reset = System.nanoTime();
    view.corePresent = PortalViewLimits.hasExitCore(EXIT, pos -> loaded(mc.level, ChunkPos.getX(pos), ChunkPos.getZ(pos)));
    view.missingAtReset = missingColumns(mc.level);
    if (view.missingAtReset == 0) view.loadedAt = view.reset;
    view.course.command(RESET);
  }

  public static void radius(int radius) {
    var view = crossing;
    if (view == null) return;
    view.minRadius = Math.min(view.minRadius, radius);
    view.maxRadius = Math.max(view.maxRadius, radius);
  }

  public static void forgotten(ChunkPos pos) {
    var view = crossing;
    if (view != null && view.crossed != 0 && inView(ChunkPositions.x(pos), ChunkPositions.z(pos))) {
      view.dropped.add(pos);
      view.loadedAt = 0;
    }
  }

  private static boolean inView(int x, int z) {
    return ChunkTrackingView.isInViewDistance(EXIT_X >> 4, 0, RADIUS, x, z);
  }

  private static int missingColumns(ClientLevel level) {
    int missing = 0;
    for (int dx = -RADIUS; dx <= RADIUS; dx++) {
      for (int dz = -RADIUS; dz <= RADIUS; dz++) {
        int x = (EXIT_X >> 4) + dx;
        if (inView(x, dz) && !loaded(level, x, dz)) missing++;
      }
    }
    return missing;
  }

  private static void link(Course c, GunProbe probe, UUID gun, String phase) {
    ConnectionScene.shoot(c, probe, new Vec3(EXIT_X, 65, 3.5), true);
    long fired = ConnectionScene.shoot(c, probe, new Vec3(2.5, 65, 8), false);
    c.aim(new Vec3(2.5, 65.62, 8), 1);
    c.await("Distant portal delivers the landmark and its surrounding terrain", 240, () -> c.readClient(mc ->
        loaded(mc.level, MARKER) && mc.level.getBlockState(MARKER).is(Blocks.GOLD_BLOCK)
            && PortalTopology.links(mc.level).stream().anyMatch(link -> link.gun().equals(gun)
                && link.exit().endpoint().center().x > EXIT_X - 1 && PortalViewReadiness.checkAndNotifyReady(link))));
    c.metric(phase + "ReadyMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - fired));
    c.await("Gold landmark visible through the portal", 120, () -> GunPixels.goldMarker(c.frame()));
    c.metric(phase + "VisibleMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - fired));
  }

  private static boolean loaded(ClientLevel level, BlockPos block) {
    return loaded(level, block.getX() >> 4, block.getZ() >> 4);
  }

  private static boolean loaded(ClientLevel level, int x, int z) {
    return level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null;
  }
}
