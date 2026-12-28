package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.ArrayList;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

final class PortalScreenVisibility {
  static final Bounds SCREEN = new Bounds(-1, -1, 1, 1);
  private static final int SIDES = 16;
  private static final double[] QUAD = {1, -1, -1, 1};
  private static final double[] RIM = new double[SIDES];

  static {
    // portal_surface.glsl samples the scene only inside the fully opened ellipse.
    // Circumscribe it so a grazing ray between vertices never loses a visible view.
    double radius = 1 / (PortalAperture.SURFACE_UV_SCALE * Math.cos(Math.PI / SIDES));
    for (int i = 0; i < SIDES; i++) RIM[i] = radius * Math.cos((2 * i + 1) * Math.PI / SIDES);
  }

  // The render thread reuses both polygons. Only the clipped screen edges escape to a view.
  private double[] rim = RIM;
  private Polygon polygon = new Polygon();
  private Polygon scratch = new Polygon();
  private final Vector4f plane = new Vector4f();

  void useBundledAperture(boolean bundled) {
    // A replacement surface shader can sample the scene anywhere on the quad.
    rim = bundled ? RIM : QUAD;
  }

  Bounds project(
      PortalEndpoint portal, Vec3 cameraPosition, Matrix4fc viewProjection, Bounds parent,
      PortalCullPlane exitPlane) {
    return project(portal, cameraPosition, viewProjection, parent, exitPlane, 0, 0);
  }

  Bounds project(
      PortalEndpoint portal, Vec3 cameraPosition, Matrix4fc viewProjection, Bounds parent,
      PortalCullPlane exitPlane, double padX, double padY) {
    return project(portal, cameraPosition, viewProjection, parent, exitPlane, padX, padY, 1);
  }

  Bounds project(
      PortalEndpoint portal, Vec3 cameraPosition, Matrix4fc viewProjection, Bounds parent,
      PortalCullPlane exitPlane, double padX, double padY, double scale) {
    if (parent == null) return null;
    var relative = cameraPosition.subtract(portal.center());
    double distance = relative.dot(portal.normal());
    if (distance < -.15) return null;
    var portalRight = portal.right();
    var normal = portal.normal();
    double inwardW = -normal.x * viewProjection.m03() - normal.y * viewProjection.m13()
        - normal.z * viewProjection.m23();
    if (Math.abs(distance) < .15 && inwardW > 0
        && Math.abs(relative.dot(portalRight)) <= portal.width() / 2
        && Math.abs(relative.dot(portal.up())) <= portal.height() / 2) {
      var eyeOnPortal = cameraPosition.subtract(portal.normal().scale(distance));
      if (exitPlane == null || exitPlane.distance(eyeOnPortal.x, eyeOnPortal.y, eyeOnPortal.z) >= 0)
        return parent;
    }
    polygon.size = 0;
    var rightAxis = portalRight.scale(scale * portal.width() / 2);
    var upAxis = portal.up().scale(scale * portal.height() / 2);
    var center = portal.center();
    for (int i = 0; i < rim.length; i++) {
      double side = rim[i];
      double top = rim[(i + rim.length * 3 / 4) % rim.length];
      polygon.next().set(
          (float) (center.x + side * rightAxis.x + top * upAxis.x - cameraPosition.x),
          (float) (center.y + side * rightAxis.y + top * upAxis.y - cameraPosition.y),
          (float) (center.z + side * rightAxis.z + top * upAxis.z - cameraPosition.z), 1);
    }
    if (exitPlane != null) {
      var relativePlane = exitPlane.relativeTo(cameraPosition);
      if (!clip(plane.set((float) relativePlane.x(), (float) relativePlane.y(),
          (float) relativePlane.z(), (float) relativePlane.offset()), 0)) return null;
    }
    for (int i = 0; i < polygon.size; i++) viewProjection.transform(polygon.vertices.get(i));
    // The filter footprint belongs to the parent's texture. Keep the actual
    // bounds unpadded for the minimum visible pixel test and viewport sizing.
    double marginX = parent.aperture == null ? 0 : parent.aperture.padX;
    double marginY = parent.aperture == null ? 0 : parent.aperture.padY;
    if (!clip(plane.set(0, 0, 0, 1), 1.0e-5F)
        || !clip(plane.set(1, 0, 0, (float) Math.min(1, marginX - parent.left)), 0)
        || !clip(plane.set(-1, 0, 0, (float) Math.min(1, marginX + parent.right)), 0)
        || !clip(plane.set(0, 1, 0, (float) Math.min(1, marginY - parent.bottom)), 0)
        || !clip(plane.set(0, -1, 0, (float) Math.min(1, marginY + parent.top)), 0)) return null;
    if (parent.aperture != null) {
      var edges = parent.aperture.edges;
      for (int i = 0; i < edges.length; i += 3)
        if (!clip(plane.set(edges[i], edges[i + 1], 0, edges[i + 2]), 0)) return null;
    }
    double left = 1, bottom = 1, right = -1, top = -1;
    for (int i = 0; i < polygon.size; i++) {
      var vertex = polygon.vertices.get(i);
      vertex.x /= vertex.w;
      vertex.y /= vertex.w;
      left = Math.min(left, vertex.x);
      bottom = Math.min(bottom, vertex.y);
      right = Math.max(right, vertex.x);
      top = Math.max(top, vertex.y);
    }
    return new Bounds(left, bottom, right, top, padX > 0 ? aperture(padX, padY) : null);
  }

  private Aperture aperture(double padX, double padY) {
    // Clipping against the previous aperture has already intersected the whole route.
    var edges = new float[polygon.size * 3];
    // Some projections invert Y. Orient each edge toward an interior point.
    double centerX = 0, centerY = 0;
    for (int i = 0; i < polygon.size; i++) {
      var vertex = polygon.vertices.get(i);
      centerX += vertex.x;
      centerY += vertex.y;
    }
    centerX /= polygon.size;
    centerY /= polygon.size;
    var before = polygon.vertices.get(polygon.size - 1);
    for (int i = 0; i < polygon.size; i++) {
      var after = polygon.vertices.get(i);
      float x = before.y - after.y;
      float y = after.x - before.x;
      if (x * (centerX - before.x) + y * (centerY - before.y) < 0) {
        x = -x;
        y = -y;
      }
      edges[3 * i] = x;
      edges[3 * i + 1] = y;
      edges[3 * i + 2] =
          (float) (Math.abs(x) * padX + Math.abs(y) * padY - x * before.x - y * before.y);
      before = after;
    }
    return new Aperture(edges, padX, padY);
  }

  private boolean clip(Vector4f plane, float threshold) {
    // A portal is usually fully inside most of the parent's edges.
    int inside = 0;
    while (inside < polygon.size && polygon.vertices.get(inside).dot(plane) >= threshold) inside++;
    if (inside == polygon.size) return true;
    scratch.size = 0;
    Vector4f before = polygon.vertices.get(polygon.size - 1);
    float a = before.dot(plane) - threshold;
    for (int i = 0; i < polygon.size; i++) {
      var after = polygon.vertices.get(i);
      float b = after.dot(plane) - threshold;
      if ((a >= 0) != (b >= 0)) scratch.next().set(before).lerp(after, a / (a - b));
      if (b >= 0) scratch.next().set(after);
      before = after;
      a = b;
    }
    var previous = polygon;
    polygon = scratch;
    scratch = previous;
    return polygon.size != 0;
  }

  private static final class Polygon {
    final ArrayList<Vector4f> vertices = new ArrayList<>(SIDES);
    int size;

    Vector4f next() {
      if (size == vertices.size()) vertices.add(new Vector4f());
      return vertices.get(size++);
    }
  }

  private record Aperture(float[] edges, double padX, double padY) {}

  record Bounds(double left, double bottom, double right, double top, Aperture aperture) {
    Bounds(double left, double bottom, double right, double top) {
      this(left, bottom, right, top, null);
    }
  }
}
