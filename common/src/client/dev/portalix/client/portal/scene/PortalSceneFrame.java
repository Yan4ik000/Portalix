package dev.portalix.client.portal.scene;

import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.terrain.PortalViewIndicesAccess;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public final class PortalSceneFrame {
  private static CameraRenderState primary;

  private PortalSceneFrame() {}

  public static void extract(DeltaTracker delta, Camera camera, CameraRenderState state) {
    PortalSceneManager.prepareLevel();
    primary = state;
    PortalSceneManager.preparePrimaryCamera(camera);
    PortalSceneManager.extractPrepared(delta);
  }

  static CameraRenderState primaryState() {
    return primary;
  }

  static void clear() {
    primary = null;
  }

  static CameraRenderState sceneState(PortalRenderScene scene) {
    return scene.rendering.state().cameraRenderState;
  }

  public static CameraRenderState currentCameraState() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? primary : sceneState(scene);
  }

  public static CameraRenderState cameraState() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? null : sceneState(scene);
  }

  public static Lightmap lightmap() {
    var scene = PortalSceneManager.activeScene();
    return scene == null ? null : scene.rendering.lightmap();
  }

  public static QuadParticleRenderState particleState(QuadParticleGroup group) {
    return PortalSceneManager.activeScene().rendering.particleState(group);
  }

  static void terrainWindow(Camera camera, CameraRenderState state, PortalTerrainWindow window) {
    ((PortalFrustumState) camera.getCullFrustum()).portalix$terrainWindow(window);
    ((PortalFrustumState) state.cullFrustum).portalix$terrainWindow(window);
  }

  static void reclaimIndices(
      LevelRenderer primary, Iterable<PortalRenderScene> visible, Iterable<PortalRenderScene> idle) {
    var dispatcher = MinecraftRenderAccess.sectionDispatcher(primary);
    ((PortalViewIndicesAccess) primary).portalix$indices().reclaim(dispatcher);
    for (var scene : visible)
      ((PortalViewIndicesAccess) scene.renderer).portalix$indices().reclaim(dispatcher);
    for (var scene : idle)
      ((PortalViewIndicesAccess) scene.renderer).portalix$indices().reclaim(dispatcher);
  }
}
