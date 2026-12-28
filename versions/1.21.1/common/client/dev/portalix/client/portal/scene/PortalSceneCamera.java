package dev.portalix.client.portal.scene;

import dev.portalix.client.mixin.camera.CameraAccessor;

public final class PortalSceneCamera extends PortalViewCamera {
  // 1.21.1 stores the biome transition in static fields on FogRenderer.
  public record WaterFog(int target, int previous, long changedAt) {}

  static final WaterFog NO_WATER_FOG = new WaterFog(-1, -1, -1L);
  public WaterFog waterFog = NO_WATER_FOG;
  private final PortalCameraRenderState state = new PortalCameraRenderState();

  public PortalCameraRenderState portalix$state() {
    return state;
  }

  public void partialTick(float partialTick) {
    ((CameraAccessor) (Object) this).portalix$partialTickTime(partialTick);
  }

  public void sampleEnvironment(Runnable sample) {
    var eye = getPosition();
    setPosition(environmentPosition());
    try {
      sample.run();
    } finally {
      setPosition(eye);
    }
  }

  void extractRenderState(float partialTick) {
    partialTick(partialTick);
    state.pos = getPosition();
    state.blockPos = getBlockPosition().immutable();
    state.orientation.set(rotation());
    writePortalState(state);
  }
}
