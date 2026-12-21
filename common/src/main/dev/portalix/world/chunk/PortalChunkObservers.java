package dev.portalix.world.chunk;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.LevelHeights;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.query.PlayerPortalVisibility;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

public final class PortalChunkObservers {
  private static final int TIER_SHIFT = 48;
  private static final long DISTANCE_MASK = (1L << TIER_SHIFT) - 1;
  private final List<ChunkPos> positions;
  private final List<ChunkPos> critical;
  private final LongOpenHashSet core;
  private final List<Demand> demands;
  private final ChunkTrackingView primaryView;
  private final int minY;
  private final int maxY;

  private PortalChunkObservers(
      List<ChunkPos> positions, List<ChunkPos> critical, List<Demand> demands,
      ChunkTrackingView primaryView, int minY, int maxY) {
    this.positions = positions;
    this.critical = critical;
    this.core = new LongOpenHashSet();
    for (var center : critical)
      for (int dx = -1; dx <= 1; dx++)
        for (int dz = -1; dz <= 1; dz++) core.add(ChunkPositions.pack(ChunkPositions.x(center) + dx, ChunkPositions.z(center) + dz));
    this.demands = demands;
    this.primaryView = primaryView;
    this.minY = minY;
    this.maxY = maxY;
  }

  public static PortalChunkObservers of(ServerPlayer player) {
    return PlayerPortalVisibility.of(player).chunkPriorities(player);
  }

  public static PortalChunkObservers create(ServerPlayer player, PlayerPortalVisibility visibility) {
    var eyes = visibility.eyes();
    var positions = new LinkedHashSet<ChunkPos>();
    positions.add(player.chunkPosition());
    var critical = new LinkedHashSet<ChunkPos>();
    critical.add(player.chunkPosition());
    for (var eye : eyes) positions.add(new ChunkPos(Mth.floor(eye.x) >> 4, Mth.floor(eye.z) >> 4));
    var demands = new ArrayList<Demand>(visibility.observers().size());
    for (var observer : visibility.observers()) {
      var exit = observer.exit();
      var center = PortalViewLimits.frontColumn(exit);
      positions.add(center);
      critical.add(center);
      demands.add(new Demand(center, observer.arrival(), observer.radius(),
          cone(observer.eye(), exit)));
    }
    return new PortalChunkObservers(List.copyOf(positions), List.copyOf(critical), demands, player.getChunkTrackingView(),
        LevelHeights.minY(player.level()), LevelHeights.maxY(player.level()));
  }

  public static LongToIntFunction loadingPriorities(List<PortalChunkObservers> observers) {
    var nearby = byRegion(observers);
    return position -> {
      int tier = 4;
      for (var observer : nearby.apply(position)) {
        tier = Math.min(tier, observer.tier(position, 1));
        if (tier == 0) break;
      }
      return tier;
    };
  }

  public static LongUnaryOperator previewPriorities(List<PortalChunkObservers> observers) {
    if (observers.size() == 1) return observers.getFirst()::priority;
    var nearby = byRegion(observers);
    return position -> {
      long best = Long.MAX_VALUE;
      for (var observer : nearby.apply(position)) best = Math.min(best, observer.priority(position));
      return best;
    };
  }

  private static LongFunction<List<PortalChunkObservers>> byRegion(List<PortalChunkObservers> observers) {
    return new LongFunction<>() {
      private Long2ObjectOpenHashMap<List<PortalChunkObservers>> regions;

      @Override
      public List<PortalChunkObservers> apply(long position) {
        if (regions == null) regions = loadingRegions(observers);
        var nearby = regions.get(region(ChunkPos.getX(position), ChunkPos.getZ(position)));
        return nearby == null ? List.of() : nearby;
      }
    };
  }

  private static Long2ObjectOpenHashMap<List<PortalChunkObservers>> loadingRegions(
      List<PortalChunkObservers> observers) {
    var regions = new Long2ObjectOpenHashMap<List<PortalChunkObservers>>();
    for (var observer : observers) {
      var occupied = new LongOpenHashSet();
      if (observer.primaryView instanceof ChunkTrackingView.Positioned primary)
        addRegions(occupied, primary.center(), primary.viewDistance() + 1);
      else observer.primaryView.forEach(position -> occupied.add(region(ChunkPositions.x(position), ChunkPositions.z(position))));
      for (var critical : observer.critical) addRegions(occupied, critical, 1);
      for (var demand : observer.demands) {
        addRegions(occupied, demand.exit, demand.radius + 1);
      }
      for (long region : occupied)
        regions.computeIfAbsent(region, ignored -> new ArrayList<>()).add(observer);
    }
    return regions;
  }

  private static void addRegions(LongOpenHashSet regions, ChunkPos center, int radius) {
    for (int x = (ChunkPositions.x(center) - radius) >> 5; x <= (ChunkPositions.x(center) + radius) >> 5; x++)
      for (int z = (ChunkPositions.z(center) - radius) >> 5; z <= (ChunkPositions.z(center) + radius) >> 5; z++)
        regions.add(ChunkPositions.pack(x, z));
  }

  private static long region(int x, int z) {
    return ChunkPositions.pack(x >> 5, z >> 5);
  }

  public long distanceSquared(long chunk) {
    return distanceSquared(chunk, positions);
  }

  public long priority(long chunk) {
    long distance = Math.min(distanceSquared(chunk), DISTANCE_MASK);
    return ((long) tier(chunk, 0) << TIER_SHIFT) | distance;
  }

  private int tier(long chunk, int portalOffset) {
    if (core.contains(chunk)) return 0;
    int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
    if (primaryView.contains(x, z)) return 1;
    int priority = 3;
    for (var demand : demands) {
      if ((demand.cone == null && !demand.arrival) || !ChunkTrackingView.isWithinDistance(
          ChunkPositions.x(demand.exit), ChunkPositions.z(demand.exit), demand.radius, x, z, true)) continue;
      if (demand.cone != null && intersects(demand.cone, x, z)) return 1 + portalOffset;
      if (demand.arrival) priority = 2;
    }
    return priority + portalOffset;
  }

  public boolean samePriority(PortalChunkObservers other) {
    if (this == other) return true;
    if (minY != other.minY || maxY != other.maxY
        || !positions.equals(other.positions) || !critical.equals(other.critical)
        || !primaryView.equals(other.primaryView) || demands.size() != other.demands.size())
      return false;
    for (int i = 0; i < demands.size(); i++) {
      var left = demands.get(i);
      var right = other.demands.get(i);
      if (!left.exit.equals(right.exit)
          || left.arrival != right.arrival || left.radius != right.radius || !Arrays.equals(left.cone, right.cone)) return false;
    }
    return true;
  }

  private boolean intersects(Plane[] cone, int x, int z) {
    double minX = x * 16.0 - 16, maxX = x * 16.0 + 32;
    double minZ = z * 16.0 - 16, maxZ = z * 16.0 + 32;
    for (var plane : cone) {
      var normal = plane.normal;
      double furthest = plane.offset
          + normal.x * (normal.x >= 0 ? maxX : minX)
          + normal.y * (normal.y >= 0 ? maxY + 17.0 : minY - 16.0)
          + normal.z * (normal.z >= 0 ? maxZ : minZ);
      if (furthest < -PortalAperture.PLANE_EPSILON) return false;
    }
    return true;
  }

  private static Plane[] cone(Vec3 eye, PortalEndpoint exit) {
    if (PortalAperture.signedDistance(exit, eye) >= -PortalAperture.PLANE_EPSILON) return null;
    var right = exit.right().scale(exit.width() / 2);
    var up = exit.up().scale(exit.height() / 2);
    var center = exit.center();
    var corners = new Vec3[] {
        center.subtract(right).subtract(up), center.add(right).subtract(up),
        center.add(right).add(up), center.subtract(right).add(up)
    };
    var towardsCenter = center.subtract(eye);
    var planes = new Plane[5];
    for (int i = 0; i < 4; i++) {
      var normal = corners[i].subtract(eye).cross(corners[(i + 1) % 4].subtract(eye)).normalize();
      if (normal.dot(towardsCenter) < 0) normal = normal.scale(-1);
      planes[i] = new Plane(normal, -normal.dot(eye));
    }
    planes[4] = new Plane(exit.normal(), -exit.normal().dot(center));
    return planes;
  }

  private static long distanceSquared(long chunk, List<ChunkPos> positions) {
    long distance = Long.MAX_VALUE;
    int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
    for (var observer : positions) {
      long dx = (long) x - ChunkPositions.x(observer), dz = (long) z - ChunkPositions.z(observer);
      distance = Math.min(distance, dx * dx + dz * dz);
    }
    return distance;
  }

  private record Demand(ChunkPos exit, boolean arrival, int radius, Plane[] cone) {}

  private record Plane(Vec3 normal, double offset) {}
}
