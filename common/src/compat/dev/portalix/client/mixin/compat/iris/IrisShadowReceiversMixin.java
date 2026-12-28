package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.iris.IrisShadowFrustum;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalShadowReceivers;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.FrustumHolder;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ShadowRenderer.class, remap = false)
abstract class IrisShadowReceiversMixin {
  @Shadow private FrustumHolder terrainFrustumHolder;

  // Only constrain ordinary directional shadows. Voxel and safe-zone passes see beyond the image.
  @WrapOperation(method = "createShadowFrustum", at = @At(value = "NEW",
      target = "net/irisshaders/iris/shadows/frustum/advanced/AdvancedShadowCullingFrustum"))
  private AdvancedShadowCullingFrustum portalix$receivers(
      Matrix4fc view, Matrix4fc projection, Vector3f light, BoxCuller box,
      Operation<AdvancedShadowCullingFrustum> original, @Local(argsOnly = true) FrustumHolder holder) {
    var camera = PortalSceneFrame.cameraState();
    if (camera != null) {
      var window = ((PortalFrustumState) camera.cullFrustum).portalix$terrainWindow();
      if (window != null) view = PortalShadowReceivers.limit(view, camera.pos, window);
    }
    if (holder == terrainFrustumHolder && PortalSceneManager.isPortalView())
      return new IrisShadowFrustum(view, projection, light, box, holder.getFrustum());
    return original.call(view, projection, light, box);
  }
}
