package dev.portalix.client.compat.sodium;

import dev.portalix.client.mixin.compat.sodium.ViewportAccessor;
import dev.portalix.client.portal.clip.PortalCullPlane;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import org.joml.FrustumIntersection;

public record SodiumPortalFrustum(
    FrustumIntersection delegate, PortalCullPlane exit, SodiumTerrainWindow window, Viewport eye) implements Frustum {
  public static Viewport drawViewport(Viewport culling) {
    return drawViewport(culling, ((ViewportAccessor) (Object) culling).portalix$frustum());
  }

  static Viewport drawViewport(Viewport culling, Frustum frustum) {
    return frustum instanceof SodiumPortalFrustum portal && portal.eye != null ? portal.eye : culling;
  }

  @Override
  public boolean testAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    return intersectsView(minX, minY, minZ, maxX, maxY, maxZ)
        && (window == null || window.classify(minX, minY, minZ, maxX, maxY, maxZ) != FrustumIntersection.OUTSIDE);
  }

  private boolean intersectsView(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    return (exit == null || exit.intersects(minX, minY, minZ, maxX, maxY, maxZ))
        && delegate.testAab(minX, minY, minZ, maxX, maxY, maxZ);
  }

  // Sodium 0.8 also calls these methods directly during section and octree traversal.
  public int intersectAab(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    int range = window == null ? FrustumIntersection.INSIDE : window.classify(minX, minY, minZ, maxX, maxY, maxZ);
    if (range == FrustumIntersection.OUTSIDE || exit != null && !exit.intersects(minX, minY, minZ, maxX, maxY, maxZ))
      return FrustumIntersection.OUTSIDE;
    int result = delegate.intersectAab(minX, minY, minZ, maxX, maxY, maxZ);
    return result == FrustumIntersection.INSIDE
            && (range == FrustumIntersection.INTERSECT || exit != null && !exit.contains(minX, minY, minZ, maxX, maxY, maxZ))
        ? FrustumIntersection.INTERSECT
        : result;
  }

  public boolean testSection(float x, float y, float z) {
    return testSectionExpanded(x, y, z, 0);
  }

  public boolean testSectionExpanded(float x, float y, float z, float expand) {
    float r = 9.125f + expand;
    // The section center is already inside both the window and its padded bounds.
    return (window == null || window.section(x, y, z))
        && intersectsView(x - r, y - r, z - r, x + r, y + r, z + r);
  }
}
