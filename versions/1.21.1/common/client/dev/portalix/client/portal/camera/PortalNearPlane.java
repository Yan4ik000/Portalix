package dev.portalix.client.portal.camera;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalCameraCollision;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalEntityMovement;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class PortalNearPlane {
  private PortalNearPlane() {}

  public static float distance(
      Camera camera, float ordinary, float far, float fov, float aspect, boolean fluidSample) {
    var player = Minecraft.getInstance().player;
    if (PortalCameraController.currentView() == null || player == null || camera.getEntity() != player) return ordinary;
    double tangent = Math.tan(Math.toRadians(fov) / 2);
    // Fit the current frame's near plane inside the volume checked for camera collisions.
    float near =
        camera.isDetached()
            ? Math.min(
                ordinary,
                (float)
                    (PortalCameraCollision.RADIUS
                        / Math.sqrt(1 + tangent * tangent * (1 + aspect * aspect))))
            : ordinary;
    Vec3 position = camera.getPosition();
    double reach = PortalAperture.MAX_APERTURE_EXTENT
        + 4 * ordinary * (1 + Math.abs(tangent) * (1 + Math.abs(aspect)));
    for (var link : PortalTopology.entrances(
        player.level(), position.x - reach, position.z - reach, position.x + reach, position.z + reach)) {
      var portal = link.entrance().endpoint();
      Vec3 relative = position.subtract(portal.center());
      double x = Math.abs(relative.dot(portal.right()));
      double y = Math.abs(relative.dot(portal.up()));
      double dx = projectionExtent(camera, portal.right(), tangent, aspect);
      double dy = projectionExtent(camera, portal.up(), tangent, aspect);
      if (x > portal.width() / 2 + ordinary * dx || y > portal.height() / 2 + ordinary * dy)
        continue;
      double distance = relative.dot(portal.normal());
      var normal = portal.normal().toVector3f();
      double forward = camera.getLookVector().dot(normal);
      double lateral = projectionRadius(camera, normal, tangent, aspect);
      double extent = Math.abs(forward) + lateral;
      double clipped = Math.max(PortalAperture.PLANE_EPSILON, Math.abs(distance)) / (2 * extent);
      if (clipped >= near) continue;
      if (!fluidSample && distance >= 0) {
        // The surface shader covers the opening even in front of the near plane.
        // Only the solid wall needs clipping. Collapsing near at every crossing
        // destroys the depth separation of distant blocks in both views.
        if (forward >= lateral) continue;
        double scale = 2 * PortalAperture.SURFACE_UV_SCALE;
        double radius = Math.hypot(x / portal.width(), y / portal.height()) * scale;
        double spread = Math.hypot(dx / portal.width(), dy / portal.height()) * scale;
        // Bound the entire eye-to-near pyramid in normalized aperture coordinates.
        if (radius < 1) clipped = Math.max(clipped, (1 - radius) / spread);
      }
      if (clipped < near && PortalEntityMovement.canTraverse(player, link)) near = (float) clipped;
    }
    // Iris reconstructs its far plane from projection coefficients; keep it representable.
    return IrisShaders.active()
        ? Math.min(ordinary, Math.max(near, far * Math.ulp(1.0F)))
        : near;
  }

  private static double projectionExtent(Camera camera, Vec3 axis, double tangent, float aspect) {
    var normal = axis.toVector3f();
    return Math.abs(camera.getLookVector().dot(normal)) + projectionRadius(camera, normal, tangent, aspect);
  }

  private static double projectionRadius(Camera camera, Vector3f axis, double tangent, float aspect) {
    return tangent * (Math.abs(camera.getUpVector().dot(axis))
        + aspect * Math.abs(camera.getLeftVector().dot(axis)));
  }
}
