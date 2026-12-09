package dev.portalix.client.portal.scene;

import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.client.renderer.state.ParticlesRenderState;

public final class PortalSceneFrame {
  private static PortalCameraRenderState primary;

  private PortalSceneFrame() {}

  public static void preparePrimary(Camera camera, PortalCameraRenderState state) {
    PortalSceneManager.prepareLevel();
    primary = state;
    PortalSceneManager.preparePrimaryCamera(camera);
  }

  public static void extract(DeltaTracker delta, Frustum frustum) {
    if (!PortalSceneManager.hasLevel()) return;
    primary.cullFrustum = frustum;
    PortalSceneManager.extractPrepared(delta);
  }

  static PortalCameraRenderState primaryState() {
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

  public static LightTexture lightmap() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? null : scene.rendering.lightmap();
  }

  public static void retainExtractedParticles(ParticlesRenderState extracted) {
    var scene = PortalSceneManager.activeScene();
    if (scene != null) scene.rendering.retainExtractedParticles(extracted);
  }

  public static QuadParticleRenderState particleState(QuadParticleGroup group) {
    return PortalSceneManager.activeScene().rendering.particleState(group);
  }

  static void terrainWindow(Camera camera, PortalCameraRenderState state, PortalTerrainWindow window) {
    ((PortalFrustumState) state.cullFrustum).portalix$terrainWindow(window);
  }

  static void reclaimIndices(
      LevelRenderer primary, Iterable<PortalRenderScene> visible, Iterable<PortalRenderScene> idle) {
    // This renderer does not stage portal index buffers for later reclamation.
  }
}
