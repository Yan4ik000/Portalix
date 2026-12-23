package dev.portalix.client.portal.terrain;

import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.scene.PortalSceneManager;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

public final class PortalTerrainDemand {
  private PortalTerrainDemand() {}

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

  public static boolean resident(Vec3 eye, Frustum frustum) {
    int radius = PortalSceneManager.terrainRadius();
    var level = Minecraft.getInstance().level;
    if (level == null || frustum == null) return false;
    var center = SectionPos.of(PortalSceneManager.terrainOrigin(eye));
    var chunks = level.getChunkSource();
    for (int x = center.x() - radius; x <= center.x() + radius; x++)
      for (int z = center.z() - radius; z <= center.z() + radius; z++) {
        if (!ChunkTrackingView.isInViewDistance(center.x(), center.z(), radius, x, z)
            || chunks.getChunk(x, z, ChunkStatus.FULL, false) != null) continue;
        if (visibleColumn(level, frustum, x, z)) return false;
      }
    return true;
  }

  public static boolean vanillaMeshesReady(LevelRenderer renderer, Vec3 eye, Frustum frustum) {
    var graph = (PortalTerrainGraphAccess) MinecraftRenderAccess.occlusionGraph(renderer);
    if (PortalSceneManager.hasPendingTerrainChanges()
        || !graph.portalix$settled(eye)) return false;
    var client = Minecraft.getInstance();
    for (long column : TerrainMeshReadiness.expected(renderer, graph))
      if (visibleColumn(client.level, frustum, ChunkPos.getX(column), ChunkPos.getZ(column)))
        return false;
    return visibleMeshesReady(renderer)
        && !PortalSceneManager.hasPendingTerrainChanges() && graph.portalix$settled(eye);
  }

  private static boolean visibleMeshesReady(LevelRenderer renderer) {
    var client = Minecraft.getInstance();
    for (var section : TerrainMeshReadiness.visible(renderer)) {
      long node = section.getSectionNode();
      var chunk = client.level.getChunkSource().getChunk(
          SectionPos.x(node), SectionPos.z(node), ChunkStatus.FULL, false);
      if (chunk == null) return false;
      var mesh = section.getSectionMesh();
      if (mesh == CompiledSectionMesh.EMPTY
          && chunk.getSection(chunk.getSectionIndexFromSectionY(SectionPos.y(node))).hasOnlyAir())
        continue;
      if (!(mesh instanceof CompiledSectionMesh compiled)
          || !TerrainMeshReadiness.ready(client, section, compiled)) return false;
    }
    return true;
  }

  private static boolean visibleColumn(
      ClientLevel level, Frustum frustum, int x, int z) {
    return frustum.isVisible(
        new AABB(x * 16.0, level.getMinY(), z * 16.0,
            x * 16.0 + 16, level.getMaxY() + 1, z * 16.0 + 16));
  }
}
