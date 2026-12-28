package dev.portalix.client.mixin.compat.iris;

import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AdvancedShadowCullingFrustum.class, remap = false)
public interface IrisShadowPlanesAccessor {
  @Accessor("planes")
  float[][] portalix$planes();

  @Accessor("planeCount")
  int portalix$planeCount();
}
