package dev.portalix.gametest.movement;

import static dev.portalix.gametest.movement.Stage.*;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.mixin.PreviewSettings;
import dev.portalix.gametest.world.InboundLag;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class TerrainDistance {
  private static final int START = X + 224;
  private static final int END = START + 768;
  private static final int HEIGHT = 172;

  private TerrainDistance() {}

  private static BlockPos marker(int x, int ring) {
    // Spread the columns across the horizon. The two north-facing mouths mirror X,
    // so the far row continues the near row on the opposite half of the screen.
    double angle = Math.toRadians(19 + 3 * (ring - 1));
    int side = x == START ? 1 : -1;
    return new BlockPos(x + side * (int) Math.round(16 * ring * Math.cos(angle)), HEIGHT + 2,
        Z - (int) Math.round(16 * ring * Math.sin(angle)));
  }

  static String missingLandmark(ClientLevel level, int x, double radius) {
    // PortalRenderScene uses this same cache. The mod's getChunk also searches
    // retained columns outside the player's ring. Never request a fallback chunk.
    var chunks = level.getChunkSource();
    for (int ring = 1; ring <= radius - 1; ring++) {
      var pos = marker(x, ring);
      var chunk = chunks.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
      if (chunk == null) return "unloaded column at " + pos;
      if (!chunk.getBlockState(pos).is(Blocks.SEA_LANTERN)) return "missing lantern at " + pos;
    }
    return null;
  }

  private static void landmarks(Level level, int x) {
    platform(level, x, HEIGHT);
    for (int ring = 1; ring <= 11; ring++) {
      var top = marker(x, ring);
      fill(level, ring % 2 == 0 ? Blocks.GOLD_BLOCK : Blocks.LAPIS_BLOCK,
          top.getX(), HEIGHT - 1, top.getZ(), top.getX(), HEIGHT + 1, top.getZ());
      level.setBlockAndUpdate(top, Blocks.SEA_LANTERN.defaultBlockState());
    }
  }

  private static void distances(Course c, int primary, int preview) {
    c.client(mc -> {
      var old = PortalixClientSettings.get();
      var settings = new PortalixClientSettings(old.showPortalCrosshair(), preview, Math.min(preview, 16),
          old.portalRecursionDepth(), old.portalAmbientSound());
      PreviewSettings.set(settings);
      mc.options.renderDistance().set(primary);
      mc.options.broadcastOptions();
    });
    c.await("Primary " + primary + ", portal " + preview + " chunks", 160, () ->
        c.readClient(mc -> mc.options.getEffectiveRenderDistance() == primary)
            && c.readServer(p -> p.requestedViewDistance() == primary));
  }

  private static void configured(Course c, Runnable action) {
    var old = c.readClient(mc -> PortalixClientSettings.get());
    int original = c.readClient(mc -> mc.options.renderDistance().get());
    try {
      action.run();
    } finally {
      c.client(mc -> {
        PreviewSettings.set(old);
        mc.options.renderDistance().set(original);
        mc.options.broadcastOptions();
      });
    }
  }

  static void transitions(Course c) {
    c.server(player -> {
      landmarks(player.level(), START);
      landmarks(player.level(), END);
    });
    configured(c, () -> {
      for (int[] pair : new int[][] {{8, 4}, {10, 6}, {6, 6}}) {
        int primary = pair[0], preview = pair[1];
        c.label("View distance " + primary + " / " + preview + " - changing center without portals");
        distances(c, primary, preview);
        c.teleport(START + .5, HEIGHT, Z - 2, -90, 0);
        checkCenterChange(c);
        var link = install(c, wall(START, HEIGHT), wall(END, HEIGHT));
        try {
          ready(c, link);
          c.await("portal radius synchronized", 100,
              () -> c.readClient(mc -> PortalixClient.portalPreviewRadius(link, primary) == preview));
          trip(c, link, primary, preview, 2);
          if (primary != preview) {
            trip(c, link, primary, preview, 0);
            trip(c, link, primary, preview, 1);
          }
        } finally {
          reset(c, link);
        }
        c.await("Exit column unloaded after portal removal", 200, () -> c.readClient(mc ->
            mc.level.getChunkSource().getChunk(END >> 4, Z >> 4, ChunkStatus.FULL, false) == null));
      }
    });
  }

  private static void checkCenterChange(Course c) {
    var pos = marker(START, 1);
    c.await("Entrance landmark loaded", 200,
        () -> c.readClient(mc -> loadedBlock(mc.level, pos, Blocks.SEA_LANTERN)));
    c.check(c.readClient(mc -> {
      var chunks = mc.level.getChunkSource();
      // Isolate the center update from the subsequent chunk drops, with no portals open.
      chunks.updateViewCenter(END >> 4, Z >> 4);
      try {
        return loadedBlock(mc.level, pos, Blocks.SEA_LANTERN);
      } finally {
        chunks.updateViewCenter(START >> 4, Z >> 4);
      }
    }), "Entrance landmark remained readable after the view center moved");
  }

  private static boolean loadedBlock(ClientLevel level, BlockPos pos, Block expected) {
    var chunk = level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
    return chunk != null && chunk.getBlockState(pos).is(expected);
  }

  private static void remoteUpdate(Course c) {
    var pos = new BlockPos(END, HEIGHT - 1, Z - 4);
    c.await("Exit platform ticking on server", 200,
        () -> c.readServer(p -> ServerLevels.of(p).getChunkSource().isPositionTicking(ChunkPositions.pack(pos))));
    c.await("Exit platform loaded on client", 100,
        () -> c.readClient(mc -> loadedBlock(mc.level, pos, Blocks.SMOOTH_STONE)));
    try (var lag = new InboundLag(c, 0)) {
      // The integrated server can share a section with the distant view, but a write
      // must not leak into the client before its block update arrives.
      lag.pause(true);
      c.check(c.readServer(p -> p.level().setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState())),
          "Server changed the exit platform");
      c.check(c.readClient(mc -> loadedBlock(mc.level, pos, Blocks.SMOOTH_STONE)),
          "Exit platform stayed unchanged while packets were held");
      lag.pause(false);
      c.await("Remote block update delivered", 100,
          () -> c.readClient(mc -> loadedBlock(mc.level, pos, Blocks.GOLD_BLOCK)));
    } finally {
      c.server(p -> p.level().setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState()));
    }
    c.await("Exit platform restored", 100,
        () -> c.readClient(mc -> loadedBlock(mc.level, pos, Blocks.SMOOTH_STONE)));
  }

  private static void trip(Course c, PortalLink link, int primary, int preview, int turnaround) {
    String mode = switch (turnaround) {
      case 0 -> "early";
      case 1 -> "during";
      default -> "complete";
    };
    String id = "distance-" + primary + "-" + preview + "-" + mode;
    c.teleport(START + .5, HEIGHT, Z - .65, -90, 0);
    c.await("landmarks at both ends", 400, () -> c.readClient(mc ->
        missingLandmark(mc.level, START, primary) == null && missingLandmark(mc.level, END, preview) == null));
    if (turnaround == 2) remoteUpdate(c);
    measure(c, id, "View distance " + primary + " / " + preview + " - " + mode + " return", () -> {
      var trace = new HorizonTrace(c, primary, preview);
      try (trace) {
        c.keys("shift", "right");
        crossed(c, link, 80);
        c.keys("shift");
        confirmed(c, link);
        if (turnaround == 2) c.await("arrival fog settled", 500, () -> c.readClient(mc -> trace.settled(0)));
        ready(c, link.inverse());
        if (turnaround == 1) c.await("intermediate radius", 90, () -> c.readClient(mc -> trace.fading()));
        c.keys("shift", "left");
        crossed(c, link.inverse(), 80);
        c.keys("shift");
        confirmed(c, link.inverse());
        c.await("return fog settled", 500, () -> c.readClient(mc -> trace.finishReturn()));
      }
      trace.verify(id, turnaround);
    });
  }

  static void benchmark(Course c) {
    long start = System.nanoTime();
    int radius = Integer.getInteger("portalix.benchmarkRadius", 12);
    c.check(radius >= 4 && radius <= 32, "Benchmark radius between 4 and 32 chunks");
    configured(c, () -> {
      distances(c, radius, radius);
      c.metric("radius", radius);
      GroundBenchmark.run(c, start, radius, Integer.getInteger("portalix.portalDistance", 128));
    });
  }
}
