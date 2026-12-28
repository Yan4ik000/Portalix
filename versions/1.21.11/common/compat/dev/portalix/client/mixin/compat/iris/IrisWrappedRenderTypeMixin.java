package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.entity.PortalEntityClipping;
import net.irisshaders.iris.layer.OuterWrappedRenderType;
import net.irisshaders.iris.layer.RenderingWrapper;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = OuterWrappedRenderType.class, remap = false)
abstract class IrisWrappedRenderTypeMixin implements PortalEntityClipping.WrappedLayer {
  @Shadow @Final private RenderType wrapped;
  @Shadow @Final private RenderingWrapper extra;

  @Override
  public RenderType portalix$clipped(PortalEntityClipMask mask) {
    // Iris gives the wrapper a dummy GUI setup. Only the wrapped layer draws the mesh.
    return new OuterWrappedRenderType("portalix_clipped", PortalEntityClipping.layer(wrapped, mask), extra);
  }
}
