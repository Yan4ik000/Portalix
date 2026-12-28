package dev.portalix.client.portal.camera;

import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalCameraCollision;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.traversal.PortalEntityMovement;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class PortalNearPlane {
  // Iris draws hands in the middle eighth of the depth buffer. Keep the wall in the far third.
  private static final double HAND_CLEARANCE = 3;

  private PortalNearPlane() {}

  public static void fitHand(Camera camera, float far, float fov, float aspect) {
    if (camera.isDetached() || !IrisShaders.active()) return;
    // At the minimum representable near distance, only moving the eye can keep the
    // whole near rectangle clear of the wall, including when looking along it.
    double tangent = Math.tan(Math.toRadians(fov) / 2);
    PortalCameraController.ensureClearance(camera, minimumNear(far) * cornerDistance(tangent, aspect) * HAND_CLEARANCE);
  }

  private static double cornerDistance(double tangent, float aspect) {
    return Math.sqrt(1 + tangent * tangent * (1 + aspect * aspect));
  }

  private static float minimumNear(float far) {
    // Keep the far plane representable when Iris converts the projection for shader packs.
    return far * Math.ulp(1.0F);
  }

  public static float distance(
      Camera camera, float ordinary, float far, float fov, float aspect) {
    var player = Minecraft.getInstance().player;
    if (PortalCameraController.currentView() == null || player == null || camera.entity() != player) return ordinary;
    double tangent = Math.tan(Math.toRadians(fov) / 2);
    boolean shaders = IrisShaders.active();
    double clearance = shaders && !camera.isDetached() ? HAND_CLEARANCE : 2;
    // Fit the current frame's near plane inside the volume checked for camera collisions.
    float near =
        camera.isDetached()
            ? Math.min(ordinary, (float) (PortalCameraCollision.RADIUS / cornerDistance(tangent, aspect)))
            : ordinary;
    Vec3 position = camera.position();
    double reach = PortalAperture.MAX_APERTURE_EXTENT
        + 4 * ordinary * (1 + Math.abs(tangent) * (1 + Math.abs(aspect)));
    for (var link : PortalTopology.entrances(
        player.level(), position.x - reach, position.z - reach, position.x + reach, position.z + reach)) {
      var portal = link.entrance().endpoint();
      Vec3 relative = position.subtract(portal.center());
      if (Math.abs(relative.dot(portal.right()))
              <= portal.width() / 2
                  + ordinary * projectionExtent(camera, portal.right(), tangent, aspect)
          && Math.abs(relative.dot(portal.up()))
              <= portal.height() / 2
                  + ordinary * projectionExtent(camera, portal.up(), tangent, aspect)) {
        double extent = projectionExtent(camera, portal.normal(), tangent, aspect);
        double distance =
            Math.max(PortalAperture.PLANE_EPSILON, Math.abs(relative.dot(portal.normal())));
        float clipped = (float) (distance / (clearance * extent));
        if (clipped < near && PortalEntityMovement.canTraverse(player, link)) near = clipped;
      }
    }
    return shaders ? Math.min(ordinary, Math.max(near, minimumNear(far))) : near;
  }

  private static double projectionExtent(Camera camera, Vec3 axis, double tangent, float aspect) {
    var normal = axis.toVector3f();
    return Math.abs(camera.forwardVector().dot(normal))
        + tangent
            * (Math.abs(camera.upVector().dot(normal))
                + aspect * Math.abs(camera.leftVector().dot(normal)));
  }
}
