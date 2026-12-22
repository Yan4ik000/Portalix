package dev.portalix.client.carry.prediction;

import dev.portalix.portal.geometry.PortalTransform;
import net.minecraft.world.phys.Vec3;

record CarryPositionCorrection(Vec3 displacement, double start) {
  private static final double DURATION = 3;

  CarryPositionCorrection transform(PortalTransform transform) {
    return new CarryPositionCorrection(transform.vector(displacement), start);
  }

  Vec3 offset(double time) {
    double t = Math.clamp((time - start) / DURATION, 0, 1);
    return displacement.scale(1 - t * t * (3 - 2 * t));
  }

  boolean complete(double time) {
    return time >= start + DURATION;
  }
}
