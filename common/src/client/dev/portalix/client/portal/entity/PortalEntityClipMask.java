package dev.portalix.client.portal.entity;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.portal.geometry.PortalAperture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

public record PortalEntityClipMask(
    PortalEndpoint portal, Vec3 anchor, boolean replica, boolean oval, boolean shadow) {
  public float bias() {
    // A flat face resting on the jamb belongs to the source. Use the same
    // shifted plane on both sides so rounding cannot erase it from both.
    return (float) (shadow || replica ? PortalAperture.PLANE_EPSILON : -PortalAperture.PLANE_EPSILON);
  }

  static boolean replicaInView(PortalEndpoint portal, Vec3 anchor, Vec3 eye, Matrix4fc viewProjection) {
    // Replica fragments lie on rays from the anchor through the aperture. If the
    // entire aperture is outside one side plane and all its rays point
    // farther out, even a held item extending past the frame cannot be visible.
    if (PortalAperture.signedDistance(portal, anchor) >= -PortalAperture.PLANE_EPSILON) return true;
    var center = portal.center().subtract(eye);
    var direction = portal.center().subtract(anchor);
    var right = portal.right();
    var plane = new Vector4f();
    for (int i = Matrix4fc.PLANE_NX; i <= Matrix4fc.PLANE_PY; i++) {
      viewProjection.frustumPlane(i, plane);
      var normal = new Vec3(plane.x, plane.y, plane.z);
      double extent = (Math.abs(normal.dot(right)) * portal.width()
          + Math.abs(normal.dot(portal.up())) * portal.height()) * .5;
      if (normal.dot(center) + plane.w + extent < -PortalAperture.PLANE_EPSILON
          && normal.dot(direction) + extent < -PortalAperture.PLANE_EPSILON) return false;
    }
    return true;
  }

  public Vector4f[] aperture() {
    if (!oval) return edges();
    var relative = anchor.subtract(portal.center());
    double x = relative.dot(portal.right()), y = relative.dot(portal.up());
    double distance = Math.abs(relative.dot(portal.normal()));
    double direction = replica ? 1 : -1;
    double width = portal.width() / 2, height = portal.height() / 2;
    var horizontal =
        new Vector4f((float) (distance / width), 0, (float) (direction * x / width), 0);
    var vertical =
        new Vector4f(0, (float) (distance / height), (float) (direction * y / height), 0);
    var depth = new Vector4f(0, 0, (float) direction, (float) distance);
    float scale = Math.max(Math.max(horizontal.length(), vertical.length()), depth.length());
    return new Vector4f[] {
      horizontal.div(scale), vertical.div(scale), depth.div(scale), new Vector4f(0, 0, 0, 1)
    };
  }

  public Vector4f[] edges() {
    var relative = anchor.subtract(portal.center());
    double x = relative.dot(portal.right());
    double y = relative.dot(portal.up());
    double distance = Math.abs(relative.dot(portal.normal()));
    double direction = replica ? 1 : -1;
    double width = portal.width() / 2, height = portal.height() / 2;
    return new Vector4f[] {
      edge(-distance, 0, direction * (width - x), width * distance),
      edge(distance, 0, direction * (width + x), width * distance),
      edge(0, -distance, direction * (height - y), height * distance),
      edge(0, distance, direction * (height + y), height * distance)
    };
  }

  private static Vector4f edge(double x, double y, double z, double w) {
    double scale = Math.max(Math.max(Math.abs(x), Math.abs(y)), Math.max(Math.abs(z), Math.abs(w)));
    if (scale == 0) return new Vector4f(0, 0, 0, 1);
    return new Vector4f(
        (float) (x / scale), (float) (y / scale), (float) (z / scale), (float) (w / scale));
  }
}
