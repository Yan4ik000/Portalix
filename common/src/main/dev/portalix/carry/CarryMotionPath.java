package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Piecewise-linear carry trajectory that may span one or more portal crossing seams.
 *
 * <p>Seam nodes record a jump in world space with {@link Node#crossing()} set to the traversed
 * link and contribute zero arc length to {@link #length}.
 */
public final class CarryMotionPath {
  public static final int MAX_POINTS = 64;
  private final List<Node> nodes;
  private final double[] distances;
  private final double length;

  public CarryMotionPath(List<Vec3> points) {
    this(points.stream().map(p -> new Node(p, null)).toArray(Node[]::new));
  }

  private CarryMotionPath(Node[] entries) {
    if (entries.length == 0 || entries.length > MAX_POINTS)
      throw new IllegalArgumentException("Invalid carry path size");
    nodes = List.of(entries);
    if (nodes.getFirst().crossing() != null)
      throw new IllegalArgumentException("Path must start in a world space");
    distances = new double[nodes.size()];
    for (int i = 1; i < nodes.size(); i++) {
      Vec3 previous = nodes.get(i - 1).point();
      Node next = nodes.get(i);
      PortalLink crossing = next.crossing();
      if (crossing != null && next.transformPoint(previous).distanceToSqr(next.point()) > 1e-10)
        throw new IllegalArgumentException(
            "Carry seam endpoints do not match its portal transform");
      distances[i] = distances[i - 1] + (crossing == null ? previous.distanceTo(next.point()) : 0);
    }
    length = distances[distances.length - 1];
  }

  public static CarryMotionPath ofNodes(List<Node> nodes) {
    return new CarryMotionPath(nodes.toArray(Node[]::new));
  }

  public List<Node> nodes() {
    return nodes;
  }

  public Vec3 vector(Vec3 vector) {
    for (Node node : nodes)
      if (node.crossing() != null) vector = node.crossing().transform().vector(vector);
    return vector;
  }

  public List<PortalLink> crossings(float partial) {
    double distance = length <= 1.0E-12 ? length : Math.clamp(partial, 0.0F, 1.0F) * length;
    var links = new ArrayList<PortalLink>();
    for (int i = 1; i < nodes.size(); i++)
      if (distances[i] <= distance && nodes.get(i).crossing() != null)
        links.add(nodes.get(i).crossing());
    return List.copyOf(links);
  }

  public Vec3 point(Vec3 point) {
    for (Node node : nodes)
      if (node.crossing() != null) point = node.transformPoint(point);
    return point;
  }

  public static CarryMotionPath stationary(Vec3 center) {
    return new CarryMotionPath(List.of(center));
  }

  public Vec3 end() {
    return nodes.getLast().point();
  }

  public Vec3 center(float partial) {
    if (length <= 1.0E-12 || partial >= 1) return end();
    double distance = Math.clamp(partial, 0.0F, 1.0F) * length;
    int index = segment(distance);
    double start = distances[index - 1];
    double span = distances[index] - start;
    return nodes.get(index - 1).point().lerp(nodes.get(index).point(), (distance - start) / span);
  }

  public Vec3 movement() {
    if (length <= 1.0E-12) return Vec3.ZERO;
    // Collision resolution may split a single diagonal step into several axis moves.
    // Release inherits the net displacement in the final frame, excluding seam offsets.
    Vec3 movement = Vec3.ZERO;
    for (int i = 1; i < nodes.size(); i++) {
      var node = nodes.get(i);
      movement = node.crossing() == null
          ? movement.add(node.point().subtract(nodes.get(i - 1).point()))
          : node.crossing().transform().vector(movement);
    }
    return movement;
  }

  private int segment(double distance) {
    for (int i = 1; i < distances.length; i++) {
      if (distance < distances[i] && distances[i] > distances[i - 1]) return i;
    }
    for (int i = distances.length - 1; i > 0; i--) {
      if (distances[i] > distances[i - 1]) return i;
    }
    throw new IllegalStateException("Moving carry path has no segment");
  }

  public AABB bounds(AABB actual) {
    Vec3 center = actual.getCenter();
    AABB result = actual.move(nodes.getFirst().point().subtract(center));
    for (int i = 1; i < nodes.size(); i++) {
      result = result.minmax(actual.move(nodes.get(i).point().subtract(center)));
    }
    return result;
  }

  public record Node(Vec3 point, PortalLink crossing, Vec3 exitOffset) {
    public Node(Vec3 point, PortalLink crossing) {
      this(point, crossing, Vec3.ZERO);
    }

    private Vec3 transformPoint(Vec3 source) {
      return crossing.transform().point(source).add(exitOffset);
    }
  }
}
