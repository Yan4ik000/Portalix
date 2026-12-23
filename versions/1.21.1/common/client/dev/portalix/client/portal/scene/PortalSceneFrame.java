package dev.portalix.client.portal.scene;

import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.culling.Frustum;

public final class PortalSceneFrame {
  private static PortalCameraRenderState primary;

  private PortalSceneFrame() {}

  public static void preparePrimary(Camera camera, PortalCameraRenderState state) {
    PortalSceneManager.prepareLevel();
    primary = state;
    PortalSceneManager.preparePrimaryCamera(camera);
  }

  public static void render(DeltaTracker delta, Frustum frustum) {
    if (!PortalSceneManager.hasLevel()) return;
    primary.cullFrustum = frustum;
    PortalViewHorizon.beginFrame(delta);
    PortalSceneManager.render(delta);
  }

  public static PortalCameraRenderState primaryState() {
    return primary;
  }

  static void clear() {
    primary = null;
  }

  static PortalCameraRenderState sceneState(PortalRenderScene scene) {
    return scene.camera.portalix$state();
  }

  static float primaryNearPlane() {
    return primary.depthNear;
  }

  public static PortalCameraRenderState currentCameraState() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? primary : sceneState(scene);
  }

  public static PortalCameraRenderState cameraState() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? null : sceneState(scene);
  }

  static void terrainWindow(PortalCameraRenderState state, PortalTerrainWindow window) {
    ((PortalFrustumState) state.cullFrustum).portalix$terrainWindow(window);
  }

}
