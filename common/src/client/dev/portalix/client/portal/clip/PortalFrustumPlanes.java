package dev.portalix.client.portal.clip;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4fc;

public final class PortalFrustumPlanes {
  private static final int CELL_SIZE = 8;

  private PortalFrustumPlanes() {}

  public static boolean hasInfiniteDepth(Matrix4fc matrix) {
    // At infinite depth one of w +/- z has no spatial component. Normalizing it
    // produces NaNs and the camera-cube inclusion loop can never finish.
    return matrix.m03() == matrix.m02() && matrix.m13() == matrix.m12() && matrix.m23() == matrix.m22()
        || matrix.m03() == -matrix.m02() && matrix.m13() == -matrix.m12() && matrix.m23() == -matrix.m22();
  }

  public static FrustumIntersection set(FrustumIntersection intersection, Matrix4fc matrix) {
    // Point/AABB tests need half-space signs, not unit normals. A rounded infinite far plane has a zero normal.
    return intersection.set(matrix, false);
  }

  public static Vec3 preparationCell(Vec3 position) {
    return new Vec3(
        Math.floor(position.x / CELL_SIZE) * CELL_SIZE,
        Math.floor(position.y / CELL_SIZE) * CELL_SIZE,
        Math.floor(position.z / CELL_SIZE) * CELL_SIZE);
  }

  public static int prepareTraversal(Frustum frustum, SectionPos center, int radius) {
    var state = (PortalFrustumState) frustum;
    state.portalix$exitPlane(null);
    // The section walk already enforces the view's horizontal and vertical radii.
    var window = state.portalix$terrainWindow();
    if (window != null && (!window.center().equals(center) || window.radius() < radius)) return 0;
    state.portalix$terrainWindow(null);
    var cell = state.portalix$preparationCell();
    if (cell == null) return 0;
    // The same relative box as intersectPreparationCell, with the eye at the low
    // corner and the minimum coordinates of each section extended by one cell.
    state.portalix$preparationCell(null);
    frustum.prepare(cell.x, cell.y, cell.z);
    return CELL_SIZE;
  }

  public static int intersectPreparationCell(
      FrustumIntersection intersection,
      Vec3 cell,
      double minX, double minY, double minZ,
      double maxX, double maxY, double maxZ) {
    // The relative box contains this world box as seen from every camera in the eight-block cell.
    return intersection.intersectAab(
        (float) (minX - (cell.x + CELL_SIZE)),
        (float) (minY - (cell.y + CELL_SIZE)),
        (float) (minZ - (cell.z + CELL_SIZE)),
        (float) (maxX - cell.x),
        (float) (maxY - cell.y),
        (float) (maxZ - cell.z));
  }
}
