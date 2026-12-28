package dev.portalix.gametest.movement;

import static dev.portalix.gametest.movement.Stage.*;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.gametest.Course;
import dev.portalix.item.PortalGunIdentity;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class GroundBenchmark {
  private static final int LANE_LENGTH = 5;
  private static final int PITCH = 2;

  private GroundBenchmark() {}

  // Surveyed on a separate normal world (seed 2187). Each lane runs north on level ground.
  private record Station(int x, int y, int z) {
    PortalEndpoint exit() {
      return new PortalEndpoint(Level.OVERWORLD, new Vec3(x + .5, y + 1, z), NORTH, UP, 1, 2);
    }

    PortalEndpoint entrance(AABB player) {
      // Use the nearest northward block boundary that keeps the backing outside the player.
      var center = new Vec3(x + .5, y + 1, Math.floor(player.minZ));
      return new PortalEndpoint(Level.OVERWORLD, center, NORTH.scale(-1), UP, 1, 2);
    }
  }

  // Each exit stays inside the previous view even at the minimum distance of four chunks.
  private static final Station[] LOCAL = {
      new Station(9, 65, 89), new Station(44, 70, 109), new Station(27, 64, 59),
      new Station(27, 64, 108), new Station(-26, 64, 123), station(0)
  };

  private static Station station(int chunkX) {
    return switch (chunkX) {
      case 0 -> new Station(6, 64, 108);
      case 64 -> new Station(1038, 63, 33);
      case 128 -> new Station(2059, 71, 468);
      case 192 -> new Station(3073, 70, 231);
      case 256 -> new Station(4104, 63, 494);
      case 320 -> new Station(5131, 69, 12);
      case 384 -> new Station(6156, 64, -579);
      case 512 -> new Station(8200, 63, 405);
      case 640 -> new Station(10253, 63, -759);
      case 768 -> new Station(12290, 71, -359);
      case 1024 -> new Station(16392, 63, -343);
      case 1280 -> new Station(20486, 75, 9);
      default -> throw new IllegalArgumentException("No surveyed station at chunk " + chunkX);
    };
  }

  static void run(Course c, long start, int radius, int stride) {
    var origin = LOCAL[0];
    c.teleport(origin.x + .5, origin.y, origin.z - .5, 180, PITCH);
    c.equip(c.variant());
    var loaded = new ArrayList<Map<String, Object>>();
    var distant = new ArrayList<Map<String, Object>>();
    var frames = new ArrayList<BufferedImage>();
    c.metric("portalDistanceChunks", stride);
    c.metric("loadedCrossings", loaded);
    c.metric("crossings", distant);
    awaitView(c, radius);
    c.await("Both banks visible before opening the first portal", 200, () -> {
      var frame = c.frame();
      if (!banksVisible(frame)) return false;
      frames.add(frame);
      return true;
    });
    c.metric("startupMs", (System.nanoTime() - start) / 1e6);

    measure(c, "loaded", "Five crossings in loaded chunks", () -> {
      for (int i = 1; i < LOCAL.length; i++) {
        if (i > 1) {
          c.mark(i + "-load");
          awaitView(c, radius);
        }
        loaded.add(cross(c, i, LOCAL[i - 1], LOCAL[i], true));
        frames.add(c.frame());
      }
    });
    measure(c, "performance", "Five crossings, " + stride + " chunks apart", () -> {
      for (int i = 1; i <= 5; i++) {
        distant.add(cross(c, i, station((i - 1) * stride), station(i * stride), false));
        frames.add(c.frame());
      }
    });
    for (int i = 0; i < LOCAL.length - 1; i++) c.save("loaded-" + i, frames.get(i));
    for (int i = 0; i <= 5; i++) c.save("station-" + i, frames.get(LOCAL.length - 1 + i));
  }

  // The river lies between two forested banks. FULL chunks can still have no visible mesh.
  private static boolean banksVisible(BufferedImage frame) {
    int width = frame.getWidth(), height = frame.getHeight();
    int left = 0, right = 0, samples = 0;
    for (int y = height / 2; y < height * 9 / 16; y += 5)
      for (int x = width / 16; x < width * 5 / 16; x += 5) {
        if (bank(frame.getRGB(x, y))) left++;
        if (bank(frame.getRGB(width - 1 - x, y))) right++;
        samples++;
      }
    return left * 2 > samples && right * 2 > samples;
  }

  private static boolean bank(int pixel) {
    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
    return Math.max(r, g) > b + 12;
  }

  private static void awaitView(Course c, int radius) {
    var center = c.readClient(mc -> mc.player.chunkPosition());
    var view = new ArrayList<ChunkPos>();
    ChunkTrackingView.of(center, radius).forEach(view::add);
    c.await("Loaded all " + view.size() + " chunks around " + center, 2400, () -> c.readClient(mc -> {
      var chunks = mc.level.getChunkSource();
      for (var pos : view)
        if (chunks.getChunk(ChunkPositions.x(pos), ChunkPositions.z(pos), ChunkStatus.FULL, false) == null)
          return false;
      return true;
    }));
  }

  private static Map<String, Object> cross(Course c, int i, Station from, Station to, boolean loaded) {
    boolean present = c.readClient(mc ->
        mc.level.getChunkSource().getChunk(to.x >> 4, to.z >> 4, ChunkStatus.FULL, false) != null);
    c.check(present == loaded, "Exit chunk " + (loaded ? "loaded" : "unloaded") + " before opening at " + to);
    c.mark(i + "-open");
    long before = System.nanoTime();
    var link = c.readServer(player -> {
      var entrance = from.entrance(player.getBoundingBox());
      var exit = to.exit();
      // Placement needs solid backing in a resident column. Only touch the
      // two mounts, as part of opening, leaving the natural ground intact.
      mount(player.level(), entrance);
      mount(player.level(), exit);
      return Portals.replace(player, PortalGunIdentity.ensure(player.getMainHandItem()), c.variant(), entrance, exit);
    });
    c.mark(i + "-pause");
    long placed = System.nanoTime();
    while (System.nanoTime() - placed < 1_000_000_000L) c.ticks(1);
    long moving = System.nanoTime();
    c.mark(i + "-walk");
    c.keys("forward", "sprint");
    crossed(c, link, 800);
    c.keys();
    long arrived = System.nanoTime();
    c.mark(i + "-look");
    double yaw = c.readClient(mc -> mc.player.getYRot());
    c.motion(80, t -> new Course.Pose(yaw + 360 * t, PITCH + 9 * Math.sin(2 * Math.PI * t)),
        () -> confirmed(c, link));
    c.check(c.readClient(mc -> mc.player.onGround() && !mc.player.isInWater()
            && Math.abs(mc.player.getX() - to.x - .5) < .5 && Math.abs(mc.player.getY() - to.y) < .05
            && mc.player.getZ() < to.z && mc.player.getZ() > to.z - LANE_LENGTH),
        "Landed on the destination path at " + to);
    return Map.of("from", from, "to", to, "openMs", (placed - before) / 1e6,
        "pauseMs", (moving - placed) / 1e6, "walkMs", (arrived - moving) / 1e6,
        "crossMs", (arrived - before) / 1e6, "lookMs", (System.nanoTime() - arrived) / 1e6);
  }
}
