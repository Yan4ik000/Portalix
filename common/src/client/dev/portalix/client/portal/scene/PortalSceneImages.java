package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.scene.PortalSceneManager.Scene;
import dev.portalix.client.portal.scene.PortalSurfaceTransitions.Surface;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.portal.PortalLink;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

final class PortalSceneImages {
  // A fully opaque opening still writes the depth of a linked window, even without a color texture.
  private static final Scene COVERED = new Scene(null, new Vector4f(1, 1, 0, 0), null, 0, null);
  private static final PortalScreenVisibility APERTURE = new PortalScreenVisibility();

  private final Map<Surface, PortalRenderScene> windows = new HashMap<>();
  private boolean openingBusy;

  static PortalSceneViewport raster(PortalRenderScene scene, PortalSceneViewport region,
      Matrix4fc projection, Matrix4fc modelView) {
    if (!ModResourceReload.bundledPortalShaders() || IrisShaders.active()) return region;
    float scale = PortalixClient.portals().apertureScale(scene.link());
    if (scale >= 1) return region;

    // Keep the full arrival terrain and target size. Only draw sections whose
    // pixels the expanding aperture can sample, including the texture filter margin.
    var visible = APERTURE.project(scene.link().entrance().endpoint(), PortalSceneFrame.primaryState().pos,
        new Matrix4f(projection).mul(modelView), scene.visible, null, 0, 0, scale);
    if (visible == null) return null;
    if (visible == scene.visible) return region;
    return PortalSceneViewport.raster(visible, region.screenWidth(), region.screenHeight());
  }

  void clear() {
    windows.clear();
    openingBusy = false;
  }

  void prepare(PortalRenderScene scene) {
    if (!scene.drawsImage) {
      // Off-screen destinations follow visible windows in the plan. A player
      // walking backwards still needs the terrain at their destination.
      if (scene.extracted && !scene.terrainPrepared) {
        if (openingBusy && scene.visible == null && !scene.camera.view.arrival) scene.extracted = false;
        else openingBusy = true;
      }
      return;
    }
    var parent = scene.path.subList(0, scene.path.size() - 1);
    windows.put(new Surface(parent, scene.link().entrance().endpoint()), scene);

    boolean approaching = scene.camera.view.arrival && scene.approachSpeed > 0;
    // A growing aperture can still be outside the screen. Once the image is
    // visible, or Iris needs its history for a crossing, it must be rendered.
    if (scene.viewport != null && (!ModResourceReload.bundledPortalShaders()
        || !PortalixClient.portals().coversView(scene.link()) || approaching && IrisShaders.active())) {
      if (scene.lastRenderedFrame == Long.MIN_VALUE) openingBusy = true;
      return;
    }

    // Share spare frame time between initial terrain walks and color passes.
    // The terrain ahead of a moving player cannot wait for an idle frame.
    boolean initialTerrain = !scene.terrainPrepared && !scene.camera.view.arrival;
    if (!PortalFrameTerrainBudget.hasTimeForPreview(initialTerrain)) openingBusy = true;
    boolean terrain = !scene.terrainPrepared || scene.needsTerrainPreparation();
    scene.drawsImage = !openingBusy && !terrain && scene.viewport != null
        && scene.lastRenderedFrame == Long.MIN_VALUE;
    scene.extracted = scene.drawsImage || terrain && (approaching || !openingBusy);
    if (scene.extracted) openingBusy = true;
  }

  Scene image(PortalRenderScene parent, PortalEndpoint entrance) {
    List<PortalLink> path = parent == null ? List.of() : parent.path;
    var scene = windows.get(new Surface(path, entrance));
    if (scene == null) return null;
    if (!scene.renderedThisFrame) return COVERED;
    var main = MinecraftRenderAccess.mainTarget(Minecraft.getInstance());
    var viewport = parent == null ? PortalSceneViewport.full(main.width, main.height) : parent.viewport;
    var uv = scene.viewport.from(viewport);
    scene.samples.align(uv, parent == null ? null : parent.samples);
    return new Scene(scene.rendering.target(), uv, scene.samples.previous(), scene.samples.phase(),
        scene.samples.reprojection());
  }
}
