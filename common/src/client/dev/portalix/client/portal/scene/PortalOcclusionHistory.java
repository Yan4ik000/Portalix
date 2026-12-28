package dev.portalix.client.portal.scene;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.scene.PortalSurfaceTransitions.Surface;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import org.lwjgl.opengl.GL15;

public final class PortalOcclusionHistory {
  private static final Map<Surface, PortalOcclusionHistory> VIEWS = new HashMap<>();

  private final PortalOccluder occluder;
  private long frame;
  private Query query;

  private PortalOcclusionHistory(PortalEndpoint entrance) {
    occluder = new PortalOccluder(entrance);
  }

  static void beginFrame(long frame) {
    VIEWS.values().removeIf(view -> {
      if (view.frame >= frame - 1) return false;
      view.release();
      return true;
    });
  }

  static void clear() {
    VIEWS.values().forEach(PortalOcclusionHistory::release);
    VIEWS.clear();
  }

  static boolean hidden(ClientLevel level, PortalRenderScene parent, PortalEndpoint entrance) {
    long frame = PortalFrameTerrainBudget.frame();
    if (!ModResourceReload.bundledPortalShaders()) return false;
    if (parent != null && (!parent.drawsImage || parent.lastRenderedFrame != frame - 1)) return false;
    var state = parent == null ? PortalSceneFrame.primaryState() : PortalSceneFrame.sceneState(parent);
    // A solid wall needs at least one full block between the eye and the opening.
    if (PortalAperture.signedDistance(entrance, state.pos) <= 1) return false;
    if (!TerrainIntegration.usesOcclusionCulling(state) || PortalSceneManager.hasPendingTerrainChanges()) return false;
    var origin = parent == null ? PortalSceneManager.terrainOrigin(state.pos)
        : PortalViewLimits.origin(parent.link().exit().endpoint());
    int radius = parent == null ? PortalSceneManager.terrainRadius() : parent.terrainRadius();
    if (PortalTerrainBackend.hasChunkChanges(origin, radius)) return false;
    var surface = new Surface(parent == null ? List.of() : parent.path, entrance);
    var history = VIEWS.computeIfAbsent(surface, key -> new PortalOcclusionHistory(key.entrance()));
    history.frame = frame;
    // The wider preparation frustum can omit the exit plane on approach.
    var frustum = (PortalFrustumState) (parent == null ? state.cullFrustum : parent.camera.view.renderFrustum);
    var window = frustum.portalix$terrainWindow();
    boolean covered = history.occluder.occluded(state.pos, frustum.portalix$exitPlane(), (wall, front) ->
        (window == null || window.containsPoint(wall.getX(), wall.getY(), wall.getZ()))
            && MinecraftRenderAccess.solidRender(level, wall)
            && level.getBlockState(front).isAir()
            && (parent == null ? PortalTerrainBackend.primaryOccluderReady(state, wall)
                : parent.rendering.isSectionVisible(wall)));
    if (!covered) {
      history.release();
      return false;
    }
    // A previous zero-sample draw cannot prove occlusion after movement or a block update.
    // Reuse it only while the whole opening is still behind opaque terrain.
    if (!MinecraftRenderAccess.openGl()) return true;
    if (history.query == null) history.query = new Query();
    return history.query.hidden();
  }

  public static Query query(PortalEndpoint entrance) {
    if (VIEWS.isEmpty()) return null;
    var view = VIEWS.get(new Surface(PortalSceneManager.path(), entrance));
    return view != null && view.frame == PortalFrameTerrainBudget.frame() ? view.query : null;
  }

  private void release() {
    if (query != null) {
      GL15.glDeleteQueries(query.id);
      query = null;
    }
  }

  public static final class Query implements AutoCloseable {
    private final int id = GL15.glGenQueries();
    private boolean pending;
    private boolean hidden;

    private Query() {}

    private boolean hidden() {
      if (pending && GL15.glGetQueryObjecti(id, GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
        hidden = GL15.glGetQueryObjecti(id, GL15.GL_QUERY_RESULT) == 0;
        pending = false;
      }
      return hidden;
    }

    public Query begin() {
      if (pending || GL15.glGetQueryi(GL15.GL_SAMPLES_PASSED, GL15.GL_CURRENT_QUERY) != 0) return null;
      GL15.glBeginQuery(GL15.GL_SAMPLES_PASSED, id);
      return this;
    }

    @Override public void close() {
      GL15.glEndQuery(GL15.GL_SAMPLES_PASSED);
      pending = true;
    }
  }
}
