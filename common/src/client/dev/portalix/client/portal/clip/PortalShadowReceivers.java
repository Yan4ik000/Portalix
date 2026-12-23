package dev.portalix.client.portal.clip;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

public final class PortalShadowReceivers {
  private PortalShadowReceivers() {}

  // Iris extrudes the receiver frustum towards the light. Shorten it before extrusion so that
  // casters outside the terrain window can still cast shadows into the portal.
  public static Matrix4fc limit(Matrix4fc matrix, Vec3 eye, PortalTerrainWindow window) {
    var w = matrix.getRow(3, new Vector4f());
    var z = matrix.getRow(2, new Vector4f());
    double lengthSquared = w.x * w.x + w.y * w.y + w.z * w.z;
    if (!(lengthSquared > 0)) return matrix;
    double scale = (z.x * w.x + z.y * w.y + z.z * w.z) / lengthSquared;
    double offset = z.w - scale * w.w;
    // Only a perspective depth row z = scale * w + offset can be shortened this way.
    if (Math.abs(z.x - scale * w.x) > 1e-6 || Math.abs(z.y - scale * w.y) > 1e-6
        || Math.abs(z.z - scale * w.z) > 1e-6 || offset == 0) return matrix;

    var center = window.center();
    double depth = w.x * (center.x() * 16 + 8 - eye.x)
        + w.y * (center.y() * 16 + 8 - eye.y) + w.z * (center.z() * 16 + 8 - eye.z) + w.w;
    // Include tracking's border sections, model overhang and a filtering margin.
    double extent = (window.radius() + 2) * 16.0;
    double far = depth + extent * (Math.abs(w.x) + Math.abs(w.y) + Math.abs(w.z));
    // Iris extracts the two depth planes as w +/- z. Scale the near plane without moving
    // it, placing the opposite plane at the farthest possible receiver, also for reversed Z.
    float sign = offset < 0 ? 1 : -1;
    double nearPlane = (1 + sign * scale) * far + sign * offset;
    if (!(nearPlane > 0 && nearPlane < 2 * far)) return matrix;
    float factor = (float) (2 * far / nearPlane);
    z.mul(factor).fma(sign * (factor - 1), w);
    return new Matrix4f(matrix).setRow(2, z);
  }
}
