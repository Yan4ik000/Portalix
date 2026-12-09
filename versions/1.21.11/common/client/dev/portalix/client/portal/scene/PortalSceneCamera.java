package dev.portalix.client.portal.scene;

import dev.portalix.client.compat.minecraft.SceneFogAccess;
import dev.portalix.client.mixin.camera.CameraAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;

public final class PortalSceneCamera extends PortalViewCamera {
  private final PortalCameraRenderState state = new PortalCameraRenderState();

  public PortalCameraRenderState portalix$state() {
    return state;
  }

  void extractInitialState(CameraRenderState state) {
    extractRenderState(state, 0);
  }

  public void extractRenderState(CameraRenderState renderState, float partialTick) {
    ((CameraAccessor) (Object) this).portalix$partialTickTime(partialTick);
    PortalCameraRenderState.extract(this, renderState, partialTick);
    PortalCameraRenderState.extract(this, state, partialTick);
    writePortalState(state);
  }

  public void extractFog(FogRenderer fog, int distance, DeltaTracker delta, float darkening, ClientLevel level) {
    var eye = position();
    setPosition(environmentPosition());
    try {
      state.fogColor.set(fog.setupFog(this, distance, delta, darkening, level));
      state.fogData = ((SceneFogAccess) fog).portalix$fogData();
    } finally {
      setPosition(eye);
    }
  }
}
