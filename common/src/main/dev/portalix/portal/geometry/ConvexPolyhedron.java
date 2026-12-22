package dev.portalix.portal.geometry;

import dev.portalix.compat.minecraft.Vectors;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ConvexPolyhedron {
  static final double EPSILON = 1.0E-9;
  private static final byte VOLUME_UNKNOWN = 0;
  private static final byte VOLUME_EMPTY = 1;
  private static final byte VOLUME_NON_EMPTY = 2;
  private static final List<Vec3> BOX_EDGES =
      List.of(Vectors.Z_AXIS, new Vec3(0, -1, 0), Vectors.X_AXIS);
  private final List<Plane> planes;
  private final List<Vec3> vertices;
  // Reference point near the polyhedron used to shift 3-plane intersections and transforms
  // toward the origin so coordinates remain well-conditioned far from (0, 0, 0).
  private final Vec3 pivot;
  private volatile List<Vec3> edgeDirections;
  private volatile AABB bounds;
  private volatile List<ConvexSweep.Projection> boxProjections;
  private volatile byte volumeState = VOLUME_UNKNOWN;

  private ConvexPolyhedron(List<Plane> planes, Vec3 pivot) {
    this.planes = List.copyOf(planes);
    this.pivot = pivot;
    var points = new ArrayList<Vec3>();
    for (int i = 0; i < planes.size(); i++) {
      Plane a = planes.get(i);
      for (int j = i + 1; j < planes.size(); j++) {
        Plane b = planes.get(j);
        for (int k = j + 1; k < planes.size(); k++) {
          Vec3 point = intersection(a, b, planes.get(k), pivot);
          if (point != null && inside(planes, point) && !containsVertex(points, point))
            points.add(point);
        }
      }
    }
    vertices = List.copyOf(points);
  }

  private ConvexPolyhedron(List<Plane> planes, Vec3 pivot, List<Vec3> vertices) {
    this.planes = List.copyOf(planes);
    this.pivot = pivot;
    this.vertices = List.copyOf(vertices);
  }

  public static ConvexPolyhedron box(AABB box) {
    var planes =
        List.of(
            new Plane(Vectors.X_AXIS, box.maxX), new Plane(new Vec3(-1, 0, 0), -box.minX),
            new Plane(Vectors.Y_AXIS, box.maxY), new Plane(new Vec3(0, -1, 0), -box.minY),
            new Plane(Vectors.Z_AXIS, box.maxZ), new Plane(new Vec3(0, 0, -1), -box.minZ));
    if (box.getXsize() <= EPSILON || box.getYsize() <= EPSILON || box.getZsize() <= EPSILON)
      return new ConvexPolyhedron(planes, box.getCenter());
    var hull =
        new ConvexPolyhedron(
            planes,
            box.getCenter(),
            List.of(
                new Vec3(box.minX, box.minY, box.minZ), new Vec3(box.minX, box.minY, box.maxZ),
                new Vec3(box.minX, box.maxY, box.minZ), new Vec3(box.minX, box.maxY, box.maxZ),
                new Vec3(box.maxX, box.minY, box.minZ), new Vec3(box.maxX, box.minY, box.maxZ),
                new Vec3(box.maxX, box.maxY, box.minZ), new Vec3(box.maxX, box.maxY, box.maxZ)));
    hull.edgeDirections = BOX_EDGES;
    hull.bounds = box;
    hull.boxProjections = List.of();
    return hull;
  }

  public List<Vec3> vertices() {
    return vertices;
  }

  List<Plane> planes() {
    return planes;
  }

  /** Returns true if the polyhedron has fewer than 4 vertices or zero (coplanar) volume. */
  public boolean isEmpty() {
    if (volumeState == VOLUME_UNKNOWN) {
      volumeState = computeDegenerate() ? VOLUME_EMPTY : VOLUME_NON_EMPTY;
    }
    return volumeState == VOLUME_EMPTY;
  }

  private boolean computeDegenerate() {
    if (vertices.size() < 4) return true;
    Vec3 origin = vertices.getFirst();
    for (int i = 1; i < vertices.size(); i++) {
      Vec3 a = vertices.get(i).subtract(origin);
      for (int j = i + 1; j < vertices.size(); j++) {
        Vec3 cross = a.cross(vertices.get(j).subtract(origin));
        for (int k = j + 1; k < vertices.size(); k++) {
          if (Math.abs(cross.dot(vertices.get(k).subtract(origin))) > EPSILON * EPSILON)
            return false;
        }
      }
    }
    return true;
  }

  public boolean contains(Vec3 point) {
    return inside(planes, point);
  }

  public Optional<Vec3> closestPoint(Vec3 point) {
    if (vertices.isEmpty()) return Optional.empty();
    if (contains(point)) return Optional.of(point);
    Vec3 closest = vertices.getFirst();
    for (Plane plane : planes) {
      Vec3 projected =
          point.subtract(
              plane.normal.scale(
                  (plane.normal.dot(point) - plane.offset) / plane.normal.lengthSqr()));
      if (contains(projected) && projected.distanceToSqr(point) < closest.distanceToSqr(point))
        closest = projected;
    }
    for (int i = 0; i < vertices.size(); i++) {
      Vec3 start = vertices.get(i);
      for (int j = i + 1; j < vertices.size(); j++) {
        Vec3 edge = vertices.get(j).subtract(start);
        Vec3 projected =
            start.add(
                edge.scale(Math.clamp(point.subtract(start).dot(edge) / edge.lengthSqr(), 0, 1)));
        if (projected.distanceToSqr(point) < closest.distanceToSqr(point)) closest = projected;
      }
    }
    return Optional.of(closest);
  }

  /**
   * Constructs outward-facing half-space planes ({@code n.dot(p) <= offset}) enclosing the
   * shadow volume cast by this polyhedron when viewed from {@code eye}.
   */
  public List<Plane> shadowFrom(Vec3 eye) {
    var shadow = new ArrayList<Plane>();
    for (var plane : planes)
      if (plane.normal.dot(eye) >= plane.offset - plane.tolerance()) shadow.add(plane);
    if (shadow.isEmpty()) return shadow;

    // Each silhouette plane goes through the eye and supports the blocker at an edge.
    var rays = vertices.stream().map(vertex -> vertex.subtract(eye)).toList();
    for (int i = 0; i < rays.size(); i++) {
      for (int j = i + 1; j < rays.size(); j++) {
        Vec3 axis = rays.get(i).cross(rays.get(j));
        double length = axis.length();
        if (length < EPSILON) continue;
        axis = axis.scale(1 / length);
        double min = 0, max = 0;
        for (var ray : rays) {
          double offset = axis.dot(ray);
          min = Math.min(min, offset);
          max = Math.max(max, offset);
        }
        if (max > EPSILON) {
          if (min < -EPSILON) continue;
          axis = axis.scale(-1);
        }
        var plane = Plane.through(axis, eye);
        if (!shadow.contains(plane)) shadow.add(plane);
      }
    }
    return shadow;
  }

  public ConvexPolyhedron intersection(ConvexPolyhedron other) {
    var result = this;
    for (Plane plane : other.planes) {
      result = result.clip(plane);
      if (result.vertices.isEmpty()) break;
    }
    return result;
  }

  public ConvexPolyhedron clip(Plane plane) {
    if (vertices.isEmpty()) return this;
    double minimum = Double.POSITIVE_INFINITY, maximum = Double.NEGATIVE_INFINITY;
    for (Vec3 vertex : vertices) {
      double distance = plane.normal.dot(vertex) - plane.offset;
      minimum = Math.min(minimum, distance);
      maximum = Math.max(maximum, distance);
    }
    if (maximum <= 0) return this;
    var clipped = new ArrayList<>(planes);
    clipped.add(plane);
    double tolerance = plane.tolerance();
    if (minimum > tolerance) return new ConvexPolyhedron(clipped, pivot, List.of());
    var points = new ArrayList<Vec3>();
    for (var vertex : vertices)
      if (plane.normal.dot(vertex) <= plane.offset + tolerance) points.add(vertex);
    // Every new vertex lies on the cut and on two existing planes.
    for (int i = 0; i < planes.size(); i++) {
      Plane a = planes.get(i);
      for (int j = i + 1; j < planes.size(); j++) {
        Vec3 point = intersection(a, planes.get(j), plane, pivot);
        if (point != null && inside(clipped, point) && !containsVertex(points, point))
          points.add(point);
      }
    }
    return new ConvexPolyhedron(clipped, pivot, points);
  }

  private static @Nullable Vec3 intersection(Plane a, Plane b, Plane c, Vec3 pivot) {
    Vec3 cross = b.normal.cross(c.normal);
    double determinant = a.normal.dot(cross);
    if (Math.abs(determinant) < EPSILON) return null;
    return cross
        .scale(a.offset - a.normal.dot(pivot))
        .add(c.normal.cross(a.normal).scale(b.offset - b.normal.dot(pivot)))
        .add(a.normal.cross(b.normal).scale(c.offset - c.normal.dot(pivot)))
        .scale(1 / determinant)
        .add(pivot);
  }

  /** Transforms this polyhedron by a rigid (orthogonal) portal transform. */
  public ConvexPolyhedron transform(PortalTransform transform) {
    Vec3 transformedPivot = transform.point(pivot);
    return new ConvexPolyhedron(
        planes.stream()
            .map(
                p -> {
                  Vec3 normal = transform.vector(p.normal);
                  return new Plane(
                      normal,
                      normal.dot(transformedPivot) + (p.offset - p.normal.dot(pivot)));
                })
            .toList(),
        transformedPivot,
        vertices.stream().map(transform::point).toList());
  }

  public AABB bounds() {
    var cached = bounds;
    if (cached != null) return cached;
    if (vertices.isEmpty()) throw new IllegalStateException("Empty polyhedron has no bounds");
    Vec3 first = vertices.getFirst();
    double minX = first.x,
        minY = first.y,
        minZ = first.z,
        maxX = first.x,
        maxY = first.y,
        maxZ = first.z;
    for (Vec3 p : vertices) {
      minX = Math.min(minX, p.x);
      minY = Math.min(minY, p.y);
      minZ = Math.min(minZ, p.z);
      maxX = Math.max(maxX, p.x);
      maxY = Math.max(maxY, p.y);
      maxZ = Math.max(maxZ, p.z);
    }
    cached = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    bounds = cached;
    return cached;
  }

  /** Sweep an axis-aligned body against this obstacle without building its polyhedron. */
  public Optional<Hit> sweepBox(AABB box, Vec3 displacement) {
    if (isEmpty()) return Optional.empty();
    // Thin or degenerate volumes use the same vertex deduplication and volume
    // test as arbitrary convex bodies.
    if (box.getXsize() <= EPSILON || box.getYsize() <= EPSILON || box.getZsize() <= EPSILON
        || box.getXsize() * box.getYsize() * box.getZsize() <= EPSILON * EPSILON)
      return box(box).sweep(displacement, this);
    var sweep = new ConvexSweep(displacement);
    if (!sweep.test(box, bounds())) return Optional.empty();
    for (var projection : boxProjections())
      if (!sweep.test(box, projection)) return Optional.empty();
    return sweep.hit();
  }

  private List<ConvexSweep.Projection> boxProjections() {
    var cached = boxProjections;
    if (cached != null) return cached;
    // Only the obstacle determines the additional face and edge axes against
    // an AABB. Reuse its projection for the approach, sliding and step tests.
    var axes = new ArrayList<>(ConvexSweep.BOX_AXES);
    for (Plane plane : planes) addAxis(axes, plane.normal.x, plane.normal.y, plane.normal.z);
    addEdgeAxes(axes, BOX_EDGES, edges());
    var projections = new ArrayList<ConvexSweep.Projection>();
    for (int i = ConvexSweep.BOX_AXES.size(); i < axes.size(); i++) {
      Vec3 axis = axes.get(i);
      projections.add(new ConvexSweep.Projection(axis, min(axis), max(axis)));
    }
    cached = List.copyOf(projections);
    boxProjections = cached;
    return cached;
  }

  public Optional<Hit> sweep(Vec3 displacement, ConvexPolyhedron obstacle) {
    if (isEmpty() || obstacle.isEmpty()) return Optional.empty();
    var axes = planeAxes(obstacle);
    int planeAxisCount = axes.size();
    var sweep = new ConvexSweep(displacement);
    for (int index = 0; ; index++) {
      Vec3 axis = separatingAxis(obstacle, axes, planeAxisCount, index);
      if (axis == null) break;
      if (!sweep.test(axis, min(axis), max(axis), obstacle.min(axis), obstacle.max(axis)))
        return Optional.empty();
    }
    return sweep.hit();
  }

  public boolean intersects(ConvexPolyhedron other) {
    if (isEmpty() || other.isEmpty()) return false;
    var axes = planeAxes(other);
    int planeAxisCount = axes.size();
    for (int index = 0; ; index++) {
      Vec3 axis = separatingAxis(other, axes, planeAxisCount, index);
      if (axis == null) break;
      if (max(axis) <= other.min(axis) + EPSILON || other.max(axis) <= min(axis) + EPSILON)
        return false;
    }
    return true;
  }

  private Vec3 separatingAxis(
      ConvexPolyhedron other, List<Vec3> axes, int planeAxisCount, int index) {
    if (index == planeAxisCount) addEdgeAxes(axes, edges(), other.edges());
    return index < axes.size() ? axes.get(index) : null;
  }

  private List<Vec3> planeAxes(ConvexPolyhedron other) {
    var axes = new ArrayList<Vec3>();
    for (Plane plane : planes) addAxis(axes, plane.normal.x, plane.normal.y, plane.normal.z);
    for (Plane plane : other.planes) addAxis(axes, plane.normal.x, plane.normal.y, plane.normal.z);
    return axes;
  }

  private static void addEdgeAxes(List<Vec3> axes, List<Vec3> edges, List<Vec3> otherEdges) {
    for (Vec3 a : edges)
      for (Vec3 b : otherEdges)
        addAxis(axes, a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x);
  }

  private static void addAxis(List<Vec3> axes, double x, double y, double z) {
    Vec3 axis = normalizeAxis(x, y, z);
    if (axis != null && !hasParallelAxis(axes, axis.x, axis.y, axis.z)) axes.add(axis);
  }

  private static @Nullable Vec3 normalizeAxis(double x, double y, double z) {
    double lengthSquared = x * x + y * y + z * z;
    if (lengthSquared < EPSILON * EPSILON) return null;
    double length = Math.sqrt(lengthSquared);
    // Skip directions too short for Vec3.normalize()-scale stability so a zero vector
    // is never appended to the axis list (which would cause parallel checks to match everything).
    if (length < 1.0E-5F) return null;
    return new Vec3(x / length, y / length, z / length);
  }

  private List<Vec3> edges() {
    var existing = edgeDirections;
    if (existing != null) return existing;
    var directions = new ArrayList<Vec3>();
    for (int i = 0; i < planes.size(); i++)
      for (int j = i + 1; j < planes.size(); j++) {
        Plane a = planes.get(i), b = planes.get(j);
        Vec3 direction = normalizeAxis(
            a.normal.y * b.normal.z - a.normal.z * b.normal.y,
            a.normal.z * b.normal.x - a.normal.x * b.normal.z,
            a.normal.x * b.normal.y - a.normal.y * b.normal.x);
        if (direction == null || hasParallelAxis(directions, direction.x, direction.y, direction.z))
          continue;
        int count = 0;
        for (Vec3 p : vertices)
          if (Math.abs(a.normal.dot(p) - a.offset) <= a.tolerance()
              && Math.abs(b.normal.dot(p) - b.offset) <= b.tolerance()
              && ++count == 2) break;
        if (count >= 2) directions.add(direction);
      }
    existing = List.copyOf(directions);
    edgeDirections = existing;
    return existing;
  }

  private static boolean hasParallelAxis(
      List<Vec3> axes, double axisX, double axisY, double axisZ) {
    for (Vec3 a : axes) {
      double x = a.y * axisZ - a.z * axisY;
      double y = a.z * axisX - a.x * axisZ;
      double z = a.x * axisY - a.y * axisX;
      if (x * x + y * y + z * z < EPSILON * EPSILON) return true;
    }
    return false;
  }

  private static boolean containsVertex(List<Vec3> vertices, Vec3 point) {
    for (Vec3 vertex : vertices) if (vertex.distanceToSqr(point) < EPSILON * EPSILON) return true;
    return false;
  }

  private double min(Vec3 axis) {
    double result = Double.POSITIVE_INFINITY;
    for (Vec3 p : vertices) result = Math.min(result, p.dot(axis));
    return result;
  }

  private double max(Vec3 axis) {
    double result = Double.NEGATIVE_INFINITY;
    for (Vec3 p : vertices) result = Math.max(result, p.dot(axis));
    return result;
  }

  private static boolean inside(List<Plane> planes, Vec3 point) {
    for (Plane plane : planes)
      if (plane.normal.dot(point) > plane.offset + plane.tolerance()) return false;
    return true;
  }

  public record Plane(Vec3 normal, double offset) {
    public Plane {
      double length = normal.length();
      if (!Double.isFinite(length) || length == 0 || !Double.isFinite(offset))
        throw new IllegalArgumentException("Invalid plane");
      normal = normal.scale(1 / length);
      offset /= length;
    }

    public double tolerance() {
      return EPSILON + 8 * Math.ulp(offset);
    }

    public Plane opposite() {
      return new Plane(normal.scale(-1), -offset);
    }

    public static Plane through(Vec3 normal, Vec3 point) {
      return new Plane(normal, normal.dot(point));
    }
  }

  public record Hit(double fraction, Vec3 normal, boolean startedInside) {}
}
