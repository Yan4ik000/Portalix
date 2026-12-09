package dev.portalix.client.portal.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public final class PortalSceneCamera extends PortalViewCamera {
  void extractInitialState(CameraRenderState state) {
    extractRenderState(state, 0);
  }

  @Override
  public void extractRenderState(CameraRenderState state, float partialTick) {
    super.extractRenderState(state, partialTick);
    state.isFrustumCaptured = false;
    state.smartCull = Minecraft.getInstance().smartCull;
    writePortalState(state);
  }
}
