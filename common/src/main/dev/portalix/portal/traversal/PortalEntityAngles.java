package dev.portalix.portal.traversal;

import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.geometry.PortalTransform;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;

public final class PortalEntityAngles {
  private PortalEntityAngles() {}

  public static PortalLookAngles transform(
      Entity entity, PortalTransform transform, float yaw, float pitch) {
    if (ProjectileOrientation.reversedYaw(entity)) {
      var angles = PortalLookAngles.transform(transform, yaw - 180, pitch);
      return new PortalLookAngles(angles.yaw() + 180, angles.pitch());
    }
    if (entity instanceof Projectile) {
      var angles = PortalLookAngles.transform(transform, -yaw, -pitch);
      return new PortalLookAngles(-angles.yaw(), -angles.pitch());
    }
    var angles = PortalLookAngles.transform(transform, yaw, pitch);
    // Minecart pitch describes a rail slope. A portal's tilt belongs to the
    // rendered body, especially while the holder suspends the rail simulation.
    return EntityMotion.isMinecart(entity) ? new PortalLookAngles(angles.yaw(), 0) : angles;
  }
}
