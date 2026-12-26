package dev.portalix.portal;

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableList;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.portal.geometry.ConvexPolyhedron;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalCollisionOpening;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArrays;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PortalTopology {
  private record Entrance(long identity, long generation) {}

  public record Opening(
      List<ConvexPolyhedron.Plane> planes, List<ConvexPolyhedron> boundary) {
    private Opening(PortalEndpoint endpoint) {
      this(PortalCollisionOpening.planes(endpoint), PortalCollisionOpening.boundary(endpoint));
    }
  }

  private record Topology(
      List<PortalLink> links,
      EntranceIndex entrances,
      Map<Entrance, PortalLink> byEntrance,
      Map<PortalLinkId, PortalLink> byId,
      Map<PortalEndpoint, Opening> openings,
      Supplier<PortalSoundPropagation.Routes> soundRoutes) {
    private static final Topology EMPTY =
        new Topology(ImmutableList.of(), new EntranceIndex(ImmutableList.of()), Map.of(), Map.of(), Map.of(),
            Suppliers.memoize(() -> PortalSoundPropagation.prepare(List.of())));
  }

  private volatile Topology topology = Topology.EMPTY;

  public static List<PortalLink> links(Level level) {
    return of(level).links();
  }

  public static PortalSoundPropagation.Routes soundRoutes(Level level) {
    return of(level).soundRoutes().get();
  }

  public static List<PortalLink> entrances(
      Level level, double minX, double minZ, double maxX, double maxZ) {
    return of(level).entrances().query(minX, minZ, maxX, maxZ);
  }

  public static List<PortalLink> intersecting(Level level, AABB bounds) {
    return intersecting(level, bounds, Vec3.ZERO);
  }

  public static List<PortalLink> intersecting(Level level, AABB bounds, Vec3 movement) {
    double margin = PortalAperture.MAX_APERTURE_EXTENT;
    return entrances(
        level,
        bounds.minX + Math.min(0, movement.x) - margin,
        bounds.minZ + Math.min(0, movement.z) - margin,
        bounds.maxX + Math.max(0, movement.x) + margin,
        bounds.maxZ + Math.max(0, movement.z) + margin);
  }

  public static PortalLink find(Level level, long entrance, long generation) {
    return of(level).byEntrance().get(new Entrance(entrance, generation));
  }

  public static PortalLink resolve(Level level, PortalLinkId id) {
    return of(level).byId().get(id);
  }

  public static Opening collisionOpening(Level level, PortalEndpoint portal) {
    var opening = of(level).openings().get(portal);
    return opening == null ? new Opening(portal) : opening;
  }

  private static Topology of(Level level) {
    return level == null ? Topology.EMPTY : ((Access) level).portalix$links().topology;
  }

  public static void updateLinks(Level level, List<PortalLink> links) {
    ((Access) level).portalix$links().update(links);
  }

  public void update(List<PortalLink> links) {
    var current = topology;
    var ordered = new ArrayList<>(links);
    ordered.sort(
        Comparator.comparing(PortalLink::gun)
            .thenComparingLong(link -> link.entrance().identity()));
    if (current.links().equals(ordered)) return;
    var byEntrance = new HashMap<Entrance, PortalLink>();
    var byId = new HashMap<PortalLinkId, PortalLink>();
    var openings = new HashMap<PortalEndpoint, Opening>();
    for (var link : ordered) {
      var portal = link.entrance().endpoint();
      byEntrance.putIfAbsent(new Entrance(link.entrance().identity(), link.generation()), link);
      byId.putIfAbsent(PortalLinkId.fromLink(link), link);
      openings.computeIfAbsent(portal, endpoint -> {
        var previous = current.openings().get(endpoint);
        return previous == null ? new Opening(endpoint) : previous;
      });
    }
    // The empty list and a pair use the same Guava implementation. Switching
    // list classes on the first link invalidates inlined movement and camera checks.
    List<PortalLink> snapshot = ImmutableList.copyOf(ordered);
    topology = snapshot.isEmpty() ? Topology.EMPTY : new Topology(
        snapshot, new EntranceIndex(snapshot), Map.copyOf(byEntrance), Map.copyOf(byId),
        Map.copyOf(openings), Suppliers.memoize(() -> PortalSoundPropagation.prepare(snapshot)));
  }

  public PortalSoundPropagation.Routes soundRoutes() {
    return topology.soundRoutes().get();
  }

  public static List<PortalLink> linkPair(UUID gun, PortalInstance blue, PortalInstance orange) {
    if (blue == null
        || orange == null
        || !blue.endpoint().dimension().equals(orange.endpoint().dimension())) return List.of();
    long generation = Math.max(blue.identity(), orange.identity());
    return List.of(
        new PortalLink(gun, generation, blue, orange),
        new PortalLink(gun, generation, orange, blue));
  }

  public interface Access {
    PortalTopology portalix$links();
  }

  static final class EntranceIndex {
    private final List<PortalLink> links;
    private final List<List<PortalLink>> singles;
    private final int[] byX;
    private final int[] byZ;

    EntranceIndex(List<PortalLink> links) {
      this.links = links;
      singles = new ArrayList<>(links.size());
      for (var link : links) singles.add(ImmutableList.of(link));
      if (links.size() <= 2) {
        byX = byZ = IntArrays.EMPTY_ARRAY;
        return;
      }
      byX = new int[links.size()];
      byZ = new int[links.size()];
      for (int i = 0; i < links.size(); i++) byX[i] = byZ[i] = i;
      IntArrays.quickSort(byX, (a, b) -> Double.compare(center(a).x, center(b).x));
      IntArrays.quickSort(byZ, (a, b) -> Double.compare(center(a).z, center(b).z));
    }

    List<PortalLink> query(double minX, double minZ, double maxX, double maxZ) {
      if (links.isEmpty()) return links;
      if (links.size() == 1)
        return inside(center(0), minX, minZ, maxX, maxZ) ? links : ImmutableList.of();
      // Most worlds have a single pair. Its four possible results are immutable
      // and already in traversal order, including when both centers coincide.
      if (links.size() == 2) {
        boolean first = inside(center(0), minX, minZ, maxX, maxZ);
        boolean second = inside(center(1), minX, minZ, maxX, maxZ);
        if (first == second) return first ? links : ImmutableList.of();
        return singles.get(first ? 0 : 1);
      }
      int startX = bound(byX, minX, true, false);
      int endX = bound(byX, maxX, true, true);
      if (startX >= endX) return ImmutableList.of();
      int startZ = bound(byZ, minZ, false, false);
      int endZ = bound(byZ, maxZ, false, true);
      int countX = endX - startX, countZ = endZ - startZ;
      if (countZ <= 0) return ImmutableList.of();
      if (countX == links.size() && countZ == links.size()) return links;
      boolean x = countX <= countZ;
      int[] axis = x ? byX : byZ;
      int end = x ? endX : endZ;
      int first = -1;
      IntArrayList selected = null;
      for (int i = x ? startX : startZ; i < end; i++) {
        int index = axis[i];
        Vec3 center = center(index);
        if (x ? center.z < minZ || center.z > maxZ : center.x < minX || center.x > maxX)
          continue;
        if (first < 0) {
          first = index;
          continue;
        }
        if (selected == null) {
          selected = new IntArrayList();
          selected.add(first);
        }
        selected.add(index);
      }
      if (selected == null) return first < 0 ? ImmutableList.of() : singles.get(first);
      selected.sort(null);
      var result = new ArrayList<PortalLink>(selected.size());
      for (int i = 0; i < selected.size(); i++) result.add(links.get(selected.getInt(i)));
      return result;
    }

    private static boolean inside(Vec3 p, double minX, double minZ, double maxX, double maxZ) {
      return p.x >= minX && p.x <= maxX && p.z >= minZ && p.z <= maxZ;
    }

    private int bound(int[] axis, double value, boolean x, boolean inclusive) {
      int low = 0, high = axis.length;
      while (low < high) {
        int middle = (low + high) >>> 1;
        Vec3 center = center(axis[middle]);
        double coordinate = x ? center.x : center.z;
        if (coordinate < value || inclusive && coordinate == value) low = middle + 1;
        else high = middle;
      }
      return low;
    }

    private Vec3 center(int index) {
      return links.get(index).entrance().endpoint().center();
    }
  }
}
