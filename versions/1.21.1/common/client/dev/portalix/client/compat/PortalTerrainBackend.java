package dev.portalix.client.compat;

import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.compat.minecraft.MinecraftSceneRenderer;
import dev.portalix.client.compat.minecraft.VanillaSceneTerrain;
import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.terrain.PortalTerrainDemand;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.scene.SceneTerrainChanges;
import dev.portalix.api.PortalEndpoint;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.LevelRenderer;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalTerrainBackend {
  private static final SceneTerrainChanges CHUNK_EVENTS = new SceneTerrainChanges();
  private static final TerrainIntegration SODIUM = TerrainIntegration.INSTANCE;
  private PortalTerrainBackend() {}

  public static void attach(LevelRenderer renderer, LevelRenderer owner) {
    var target = (LevelRendererAccessor) renderer;
    target.portalix$sections(owner.getSectionRenderDispatcher());
    if (SODIUM != null) {
      target.portalix$viewArea(((LevelRendererAccessor) owner).portalix$viewArea());
      SODIUM.attach(renderer, owner);
    } else VanillaSceneTerrain.attach(renderer, owner);
  }

  public static void detach(LevelRenderer renderer) {
    var target = (LevelRendererAccessor) renderer;
    target.portalix$viewArea(null);
    target.portalix$sections(null);
    if (SODIUM != null) SODIUM.release(renderer);
  }

  public static void restorePrimary() {
    if (SODIUM != null) SODIUM.restorePrimary();
  }

  public static void exchangePrimary(@Nullable LevelRenderer renderer) {
    invalidatePrimaryDemand();
    if (SODIUM != null) {
      SODIUM.exchangePrimary(renderer);
      return;
    }
    var primary = Minecraft.getInstance().levelRenderer;
    // Publish the new worker eye before advancing the sort space, including when
    // the camera crosses a portal without a previously rendered destination.
    primary.getSectionRenderDispatcher().setCamera(PortalSceneFrame.primaryState().pos);
    VanillaSceneTerrain.exchangePrimary(renderer, primary);
  }

  public static void retargetView(LevelRenderer renderer) {
    if (SODIUM != null) SODIUM.retarget(renderer);
  }

  public static void invalidateOcclusion(LevelRenderer renderer) {
    invalidatePrimaryDemand();
    if (SODIUM != null) SODIUM.invalidateOcclusion(renderer);
  }

  public static boolean usesVanillaChunkEvents() {
    return SODIUM == null;
  }

  public static boolean meshesReady(LevelRenderer renderer, PortalCameraRenderState camera) {
    return SODIUM != null ? SODIUM.meshesReady(renderer, camera)
        : PortalTerrainDemand.vanillaMeshesReady(renderer, camera.pos, camera.cullFrustum);
  }

  public static boolean primaryOccludes(PortalCameraRenderState camera, PortalEndpoint portal) {
    if (!TerrainIntegration.usesOcclusionCulling(camera) || hasChunkChanges(
        PortalSceneManager.terrainOrigin(camera.pos), PortalSceneManager.terrainRadius())) return false;
    var right = portal.right().scale(portal.width() / 2);
    var up = portal.up().scale(portal.height() / 2);
    var center = portal.center();
    double x = Math.abs(right.x) + Math.abs(up.x) + .5;
    double y = Math.abs(right.y) + Math.abs(up.y) + .5;
    double z = Math.abs(right.z) + Math.abs(up.z) + .5;
    var bounds = new AABB(center.x - x, center.y - y, center.z - z,
        center.x + x, center.y + y, center.z + z);
    var renderer = Minecraft.getInstance().levelRenderer;
    return SODIUM != null ? SODIUM.primaryOccludes(camera, bounds)
        : VanillaSceneTerrain.occludes(renderer, camera, bounds);
  }

  public static boolean primaryOccluderReady(PortalCameraRenderState camera, BlockPos wall) {
    var renderer = Minecraft.getInstance().levelRenderer;
    if (!MinecraftSceneRenderer.isSectionVisible(renderer, wall)) return false;
    if (SODIUM != null) return SODIUM.primaryOccluderReady(camera, wall);
    return ((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea area
        && area.canOcclude(renderer, camera);
  }

  public static void invalidatePrimaryDemand() {
    if (SODIUM == null) VanillaSceneTerrain.changed();
  }

  public static boolean hasChunkChanges(Vec3 position, int viewDistance) {
    return PortalTerrainDemand.affectedBy(
        CHUNK_EVENTS.addedLoadedChunks, CHUNK_EVENTS.removedLoadedChunks,
        CHUNK_EVENTS.addedEmptySections, CHUNK_EVENTS.removedEmptySections,
        position, viewDistance);
  }

  public static boolean publishChunkChanges(LevelRenderer renderer, Vec3 position, int viewDistance) {
    return hasChunkChanges(position, viewDistance);
  }

  public static LongSet captureChanges(ClientChunkCache chunks) {
    var events = CHUNK_EVENTS;
    events.clear();
    ((MinecraftPortalChunks.Access) chunks).portalix$chunks().drainChanges(events);
    if (!events.addedLoadedChunks.isEmpty() || !events.removedLoadedChunks.isEmpty()
        || !events.addedEmptySections.isEmpty() || !events.removedEmptySections.isEmpty())
      invalidatePrimaryDemand();
    return events.removedLoadedChunks;
  }

  public static void unloadColumns(LevelRenderer renderer, LongSet removed) {
    if (SODIUM == null) {
      ((PortalTranslucentIndices.Access) renderer).portalix$indices().unload(removed);
      VanillaSceneTerrain.unloadColumns(renderer, removed);
    }
  }
}
