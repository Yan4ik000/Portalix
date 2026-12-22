package dev.portalix.client.compat.minecraft;

import net.minecraft.world.phys.Vec3;

/** All loaded columns have the same height. Clip that axis and compute reciprocals once per ray. */
final class SoundColumnRay {
  private static final double EPSILON = 1e-7;
  private final Vec3 start;
  private final Vec3 end;
  private final double invX;
  private final double invZ;
  private final double near;
  private final double far;
  private double first;
  private double last;

  SoundColumnRay(Vec3 start, Vec3 end, int minY, int maxYExclusive) {
    this.start = start;
    this.end = end;
    invX = 1 / (end.x - start.x);
    invZ = 1 / (end.z - start.z);
    first = 0;
    last = 1;
    if (!clip(start.y, 1 / (end.y - start.y), minY, maxYExclusive)) last = -1;
    near = first;
    far = last;
  }

  private boolean clip(double origin, double inverse, double min, double max) {
    // Include both adjacent columns for a ray along a shared boundary.
    min -= EPSILON;
    max += EPSILON;
    if (Double.isInfinite(inverse)) return origin >= min && origin <= max;
    double a = (min - origin) * inverse;
    double b = (max - origin) * inverse;
    first = Math.max(first, Math.min(a, b));
    last = Math.min(last, Math.max(a, b));
    return first <= last;
  }

  boolean intersects(int minX, int minZ, int size) {
    first = near;
    last = far;
    return near <= far && clip(start.x, invX, minX, minX + size)
        && clip(start.z, invZ, minZ, minZ + size);
  }

  Vec3 entry() {
    return first == 0 ? start : start.lerp(end, first);
  }

  Vec3 exit() {
    return start.lerp(end, last);
  }
}
