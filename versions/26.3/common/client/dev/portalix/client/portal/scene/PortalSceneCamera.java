package dev.portalix.client.portal.scene;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public final class PortalSceneCamera extends PortalViewCamera {
  void extractInitialState(CameraRenderState state) {
    extractRenderState(state, DeltaTracker.ZERO);
  }

  @Override
  public void extractRenderState(CameraRenderState state, DeltaTracker delta) {
    super.extractRenderState(state, delta);
    state.isFrustumCaptured = false;
    state.smartCull = Minecraft.getInstance().smartCull;
    writePortalState(state);
  }
}
