package dev.portalix.client.particle;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;

/** The shared particle queue can contain quads from distant portal exits. */
public final class PortalParticleFrustum {
  private static final Matrix4f clip = new Matrix4f();
  private static final FrustumIntersection planes = new FrustumIntersection();
  private static boolean active;

  private PortalParticleFrustum() {}

  public static void begin(Matrix4fc projection, Matrix4fc modelView) {
    projection.mul(modelView, clip);
    planes.set(clip);
    active = clip.isFinite();
  }

  public static void end() {
    active = false;
  }

  public static boolean outside(float x, float y, float z, float size, Quaternionf rotation) {
    if (!active) return false;
    // The final interpolated quad can extend beyond the particle's collision box.
    // Enclose all four rotated corners and leave room for GPU rounding at the edges.
    float radius = Math.abs(size) * 1.415f * Math.max(1, rotation.lengthSquared()) + .01f;
    return !planes.testSphere(x, y, z, radius);
  }
}
