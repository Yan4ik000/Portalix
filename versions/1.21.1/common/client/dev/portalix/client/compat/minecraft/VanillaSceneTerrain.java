package dev.portalix.client.compat.minecraft;

import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.clip.PortalFrustumState;
import dev.portalix.client.portal.scene.PortalCameraRenderState;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalInitialTerrainVisibility;
import dev.portalix.client.portal.terrain.PortalRenderSections;
import dev.portalix.client.portal.terrain.PortalTerrainColumns;
import dev.portalix.client.portal.terrain.PortalTerrainDemand;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class VanillaSceneTerrain {
  private static final PortalInitialTerrainVisibility VISIBILITY = new PortalInitialTerrainVisibility();
  private static long revision;

  private VanillaSceneTerrain() {}

  public static void changed() {
    revision++;
  }

  public static void attach(LevelRenderer renderer, LevelRenderer owner) {
    var target = (LevelRendererAccessor) renderer;
    if (!(((LevelRendererAccessor) owner).portalix$viewArea() instanceof PortalTerrainViewArea main)) return;
    var center = SectionPos.of(PortalSceneManager.terrainOrigin(PortalSceneManager.camera().getPosition()));
    int radius = PortalSceneManager.terrainRadius();
    if (target.portalix$viewArea() instanceof PortalTerrainViewArea view && view.storage() == main.storage()) {
      view.radius(radius);
      view.repositionCamera(center);
    } else {
      target.portalix$viewArea(new PortalTerrainViewArea(owner.getSectionRenderDispatcher(),
          Minecraft.getInstance().level, radius, renderer, main, center));
    }
  }

  public static void preparePrimary(LevelRenderer renderer, PortalCameraRenderState camera) {
    if (((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea area) {
      area.radius(PortalSceneManager.terrainRadius());
      area.repositionCamera(SectionPos.of(PortalSceneManager.terrainOrigin(camera.pos)));
    }
  }

  public static void exchangePrimary(@Nullable LevelRenderer renderer, LevelRenderer primary) {
    var source = (LevelRendererAccessor) primary;
    var target = (LevelRendererAccessor) renderer;
    // A resource reload replaces the section storage. Never promote a view that
    // still refers to meshes released by the previous dispatcher.
    boolean prepared = target != null && source.portalix$viewArea() instanceof PortalTerrainViewArea main
        && target.portalix$viewArea() instanceof PortalTerrainViewArea view && view.storage() == main.storage();
    ((PortalTranslucentIndices.Access) primary).portalix$indices().exchange(
        prepared ? ((PortalTranslucentIndices.Access) renderer).portalix$indices() : null);
    if (!prepared) return;

    // In 1.21.1 the traversal state lives on the view area, alongside its radius.
    var area = source.portalix$viewArea();
    source.portalix$viewArea(target.portalix$viewArea());
    target.portalix$viewArea(area);
    var visible = source.portalix$visibleSections();
    source.portalix$visibleSections(target.portalix$visibleSections());
    target.portalix$visibleSections(visible);
  }

  public static void prepare(LevelRenderer renderer, boolean smartCull, Camera camera, Frustum frustum) {
    var access = (LevelRendererAccessor) renderer;
    var area = (PortalTerrainViewArea) access.portalix$viewArea();
    var window = (PortalFrustumState) frustum;
    if (!area.prepare(revision, camera.getPosition(), window, smartCull)) return;
    var visible = access.portalix$visibleSections();
    visible.clear();
    var height = area.getLevelHeightAccessor();
    VISIBILITY.collect(PortalTerrainColumns.current(), camera.getPosition(),
        smartCull, area.getViewDistance(), height.getSectionsCount(), height.getMinSection(),
        area.storage(), frustum, visible);
  }

  public static boolean occludes(LevelRenderer renderer, PortalCameraRenderState camera, AABB bounds) {
    var access = (LevelRendererAccessor) renderer;
    if (!(access.portalix$viewArea() instanceof PortalTerrainViewArea area)) return false;
    if (!PortalTerrainDemand.containsBounds(area.getCameraSectionPos(), area.getViewDistance(),
        area.storage().minY(), area.storage().maxY(), bounds)) return false;
    prepare(renderer, TerrainIntegration.usesOcclusionCulling(camera),
        Minecraft.getInstance().gameRenderer.getMainCamera(), camera.cullFrustum);
    for (var section : access.portalix$visibleSections())
      if (section.getBoundingBox().intersects(bounds)) return false;
    return area.canOcclude(renderer, camera);
  }

  public static void compiled(LevelRenderer renderer, int x, int y, int z) {
    if (((LevelRendererAccessor) renderer).portalix$viewArea() instanceof PortalTerrainViewArea area)
      area.compiled(x, y, z);
  }

  public static PortalRenderSections sectionStorage(LevelRenderer renderer) {
    var area = ((LevelRendererAccessor) renderer).portalix$viewArea();
    return area instanceof PortalTerrainViewArea view ? view.storage() : null;
  }

  public static void unloadColumns(LevelRenderer renderer, LongSet removed) {
    var sections = sectionStorage(renderer);
    if (sections == null) return;
    for (long chunk : removed)
      sections.removeColumn(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), RenderSection::releaseBuffers);
    changed();
  }
}
