package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.clip.PortalCullPlane;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

final class PortalOccluder {
  @FunctionalInterface
  interface Face {
    boolean opaque(BlockPos wall, BlockPos front);
  }

  private final Axis depth;
  private final Axis u;
  private final Axis v;
  private final int sign;
  private final Vec3 center;
  private final double halfWidth;
  private final double halfHeight;
  private int layer = Integer.MIN_VALUE;

  PortalOccluder(PortalEndpoint entrance) {
    var normal = entrance.normal();
    depth = normal.x != 0 ? Axis.X : normal.y != 0 ? Axis.Y : Axis.Z;
    u = depth == Axis.X ? Axis.Y : Axis.X;
    v = depth == Axis.Z ? Axis.Y : Axis.Z;
    // A single depth slice covers the whole rectangle only for block-aligned mounts.
    sign = normal.get(u) == 0 && normal.get(v) == 0 ? (int) normal.get(depth) : 0;
    center = entrance.center();
    var right = entrance.right().scale(entrance.width() / 2);
    var up = entrance.up().scale(entrance.height() / 2);
    halfWidth = Math.abs(right.get(u)) + Math.abs(up.get(u));
    halfHeight = Math.abs(right.get(v)) + Math.abs(up.get(v));
  }

  static boolean projectsFromEye(Matrix4fc projection, Matrix4fc view) {
    // View bobbing can translate either matrix. Then rays through the opening
    // no longer start at the world-space eye used for the wall footprint.
    return view.m30() == 0 && view.m31() == 0 && view.m32() == 0
        && projection.m30() == 0 && projection.m31() == 0 && projection.m33() == 0;
  }

  boolean occluded(Vec3 eye, PortalCullPlane exit, Face face) {
    double distance = sign * (eye.get(depth) - center.get(depth));
    if (distance <= 1) return false;
    // Probe one block layer per frame. A successful layer stays first, but the
    // footprint and every opaque face are checked again even for a stationary eye.
    int first = (int) Math.ceil(sign * center.get(depth) + PortalSurfaceMesh.NORMAL_OFFSET);
    double limit = sign * eye.get(depth) - 1;
    if (layer < first || layer > limit) layer = first;
    if (layer > limit) return false;
    if (covered(eye, exit, face, (layer - sign * center.get(depth)) / distance)) return true;
    layer++;
    return false;
  }

  private boolean covered(Vec3 eye, PortalCullPlane exit, Face face, double t) {
    double x = center.get(u) + t * (eye.get(u) - center.get(u));
    double y = center.get(v) + t * (eye.get(v) - center.get(v));
    double w = (1 - t) * halfWidth + 1e-4;
    double h = (1 - t) * halfHeight + 1e-4;
    int front = sign * layer - (sign < 0 ? 1 : 0);
    for (int i = (int) Math.floor(x - w); i <= Math.floor(x + w); i++) {
      for (int j = (int) Math.floor(y - h); j <= Math.floor(y + h); j++) {
        var wall = block(front - sign, i, j);
        if (exit != null && !exit.contains(wall.getX(), wall.getY(), wall.getZ(),
            wall.getX() + 1, wall.getY() + 1, wall.getZ() + 1)) return false;
        if (!face.opaque(wall, block(front, i, j))) return false;
      }
    }
    return true;
  }

  private BlockPos block(int d, int i, int j) {
    return switch (depth) {
      case X -> new BlockPos(d, i, j);
      case Y -> new BlockPos(i, d, j);
      case Z -> new BlockPos(i, j, d);
    };
  }
}
