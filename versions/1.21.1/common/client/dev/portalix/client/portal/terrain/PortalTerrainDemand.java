package dev.portalix.client.portal.terrain;

import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.clip.PortalTerrainWindow;
import dev.portalix.client.portal.scene.PortalSceneManager;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;

public final class PortalTerrainDemand {
  private PortalTerrainDemand() {}

  // The visible list cannot prove occlusion for the part of a portal outside the graph.
  public static boolean containsBounds(SectionPos center, int radius, int minY, int maxY, AABB bounds) {
    int bottom = SectionPos.posToSectionCoord(bounds.minY);
    int top = SectionPos.posToSectionCoord(bounds.maxY);
    return bottom >= minY && top <= maxY
        && new PortalTerrainWindow(center, radius).classifyOffsets(
            SectionPos.posToSectionCoord(bounds.minX) - center.x(), bottom - center.y(),
            SectionPos.posToSectionCoord(bounds.minZ) - center.z(),
            SectionPos.posToSectionCoord(bounds.maxX) - center.x(), top - center.y(),
            SectionPos.posToSectionCoord(bounds.maxZ) - center.z()) == FrustumIntersection.INSIDE;
  }

  static boolean affectsConnectivity(SectionPos center, int radius, int minY, int maxY,
      int x, int y, int z) {
    // When the camera is above or below the world, traversal seeds the nearest boundary layer.
    return (Math.abs(y - center.y()) <= radius || y == Math.clamp(center.y(), minY, maxY))
        && ChunkTrackingView.isInViewDistance(center.x(), center.z(), radius, x, z);
  }

  public static boolean affectedBy(
      LongSet addedChunks, LongSet removedChunks, LongSet addedEmptySections, LongSet removedEmptySections,
      Vec3 position, int viewDistance) {
    var center = SectionPos.of(position);
    int radius = viewDistance + 1;
    // Connectivity can enter from any side, including just beyond the visible boundary.
    return changedColumns(addedChunks, center, radius)
        || changedColumns(removedChunks, center, radius)
        || changedSections(addedEmptySections, center, radius)
        || changedSections(removedEmptySections, center, radius);
  }

  private static boolean changedColumns(LongSet columns, SectionPos center, int radius) {
    for (long column : columns)
      if (Math.abs(ChunkPos.getX(column) - center.x()) <= radius
          && Math.abs(ChunkPos.getZ(column) - center.z()) <= radius) return true;
    return false;
  }

  private static boolean changedSections(LongSet sections, SectionPos center, int radius) {
    for (long section : sections)
      if (Math.abs(SectionPos.x(section) - center.x()) <= radius
          && Math.abs(SectionPos.y(section) - center.y()) <= radius
          && Math.abs(SectionPos.z(section) - center.z()) <= radius) return true;
    return false;
  }

  enum Residency { MISSING, VISIBLE_ONLY, COMPLETE }

  public static boolean resident(Vec3 eye, Frustum frustum) {
    return residency(eye, frustum) != Residency.MISSING;
  }

  static Residency residency(Vec3 eye, Frustum frustum) {
    int radius = PortalSceneManager.terrainRadius();
    var level = Minecraft.getInstance().level;
    if (level == null || frustum == null) return Residency.MISSING;
    var result = Residency.COMPLETE;
    var center = SectionPos.of(PortalSceneManager.terrainOrigin(eye));
    var chunks = level.getChunkSource();
    for (int x = center.x() - radius; x <= center.x() + radius; x++)
      for (int z = center.z() - radius; z <= center.z() + radius; z++) {
        if (!ChunkTrackingView.isInViewDistance(center.x(), center.z(), radius, x, z)
            || chunks.getChunk(x, z, ChunkStatus.FULL, false) != null) continue;
        if (visibleColumn(level, frustum, x, z)) return Residency.MISSING;
        result = Residency.VISIBLE_ONLY;
      }
    return result;
  }

  public static boolean vanillaMeshesReady(LevelRenderer renderer, Vec3 eye, Frustum frustum) {
    for (var section : ((LevelRendererAccessor) renderer).portalix$visibleSections()) {
      if (section.isDirty() || section.getCompiled() == CompiledSection.UNCOMPILED) return false;
      // Scheduling clears dirty even while the old mesh is still in use. Follow the newest task only.
      var rebuild = section.lastRebuildTask;
      if (rebuild != null && !((TerrainRebuildStatus) rebuild).portalix$published()) return false;
    }
    return !PortalSceneManager.hasPendingTerrainChanges();
  }

  private static boolean visibleColumn(
      ClientLevel level, Frustum frustum, int x, int z) {
    return frustum.isVisible(
        new AABB(x * 16.0, level.getMinBuildHeight(), z * 16.0,
            x * 16.0 + 16, level.getMaxBuildHeight(), z * 16.0 + 16));
  }
}
