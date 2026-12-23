package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalShadowReceivers;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import net.irisshaders.iris.shadows.ShadowRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = ShadowRenderer.class, remap = false)
abstract class IrisShadowReceiversMixin {
  // Only constrain ordinary directional shadows. Voxel and safe-zone passes see beyond the image.
  @ModifyArg(method = "createShadowFrustum", index = 0, at = @At(value = "INVOKE",
      target = "Lnet/irisshaders/iris/shadows/frustum/advanced/AdvancedShadowCullingFrustum;<init>(Lorg/joml/Matrix4fc;Lorg/joml/Matrix4fc;Lorg/joml/Vector3f;Lnet/irisshaders/iris/shadows/frustum/BoxCuller;)V"))
  private Matrix4fc portalix$receivers(Matrix4fc projectionView) {
    var camera = PortalSceneFrame.cameraState();
    if (camera == null) return projectionView;
    var window = ((PortalFrustumState) camera.cullFrustum).portalix$terrainWindow();
    return window == null ? projectionView : PortalShadowReceivers.limit(projectionView, camera.pos, window);
  }
}
