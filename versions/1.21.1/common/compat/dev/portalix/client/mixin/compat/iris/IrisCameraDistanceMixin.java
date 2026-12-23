package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.portal.scene.PortalAtmosphere;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.function.DoubleSupplier;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.uniforms.CameraUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CameraUniforms.class, remap = false)
abstract class IrisCameraDistanceMixin {
  // Iris normally publishes a constant 0.05, but the near plane can move at the rim.
  @WrapOperation(method = "addCameraUniforms", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/gl/uniform/UniformHolder;uniform1f(Lnet/irisshaders/iris/gl/uniform/UniformUpdateFrequency;Ljava/lang/String;Ljava/util/function/DoubleSupplier;)Lnet/irisshaders/iris/gl/uniform/UniformHolder;"))
  private static UniformHolder portalix$nearPlane(UniformHolder uniforms, UniformUpdateFrequency frequency,
      String name, DoubleSupplier value, Operation<UniformHolder> original) {
    if (!"near".equals(name)) return original.call(uniforms, frequency, name, value);
    DoubleSupplier near = () -> {
      var camera = PortalSceneFrame.currentCameraState();
      return camera == null ? value.getAsDouble() : camera.depthNear;
    };
    return original.call(uniforms, UniformUpdateFrequency.PER_FRAME, name, near);
  }

  @ModifyReturnValue(method = "getRenderDistanceInBlocks", at = @At("RETURN"))
  private static int portalix$viewDistance(int nativeDistance) {
    var camera = PortalSceneFrame.currentCameraState();
    if (camera == null || !PortalSceneManager.adjustingTerrainDistance()) return nativeDistance;
    return Math.round(PortalAtmosphere.renderDistanceEnd(camera.pos));
  }
}
