package dev.portalix.test.client.mixin;

import dev.portalix.test.client.PortalFallingViewCase;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class RegressionZoomMixin implements PortalFallingViewCase.Zoom {
  @Unique private boolean portalix$zoom;

  @Override public void portalix$zoomForFallingView(boolean active) { portalix$zoom = active; }

  @Inject(method = "extractRenderState", at = @At("RETURN"))
  private void zoomForFallingView(CameraRenderState state, DeltaTracker delta, CallbackInfo callback) {
    if (!portalix$zoom) return;
    var projection = state.projectionMatrix;
    float focalLength = (float) (1 / Math.tan(Math.toRadians(PortalFallingViewCase.VERTICAL_FOV / 2)));
    projection.m00(projection.m00() * focalLength / projection.m11());
    projection.m11(focalLength);
  }
}
