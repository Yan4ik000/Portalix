package dev.portalix.client.compat.iris;

import dev.portalix.client.mixin.compat.iris.IrisShadowPlanesAccessor;
import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.FrustumIntersection;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

public final class IrisShadowFrustum extends AdvancedShadowCullingFrustum {
  private final ShadowCasterVisibility visibility;
  private final ShadowCasterVisibility.Test test = super::checkCornerVisibility;

  public IrisShadowFrustum(Matrix4fc view, Matrix4fc projection, Vector3f light, BoxCuller box, Frustum previous) {
    super(view, projection, light, box);
    var access = (IrisShadowPlanesAccessor) (Object) this;
    visibility = ShadowCasterVisibility.prepare(previous instanceof IrisShadowFrustum last ? last.visibility : null,
        access.portalix$planes(), access.portalix$planeCount());
  }

  // Iris still applies the current distance culler and builds fresh lists from resident meshes.
  @Override
  protected int checkCornerVisibility(float x0, float y0, float z0, float x1, float y1, float z1) {
    return visibility.classify(test, x0, y0, z0, x1, y1, z1);
  }

  // Sodium 0.8 also calls this method directly, bypassing the box test. Its section radius
  // includes one block of model overhang and an eighth-block floating-point margin.
  public boolean testSection(float x, float y, float z) {
    float r = 9.125f;
    return checkCornerVisibility(x - r, y - r, z - r, x + r, y + r, z + r) != FrustumIntersection.OUTSIDE;
  }
}
