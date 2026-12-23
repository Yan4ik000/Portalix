package dev.portalix.client.portal.terrain;

import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.minecraft.SceneExtractorAccess;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import it.unimi.dsi.fastutil.longs.LongCollection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;

final class TerrainMeshReadiness {
  private static final ChunkSectionLayer[] LAYERS = ChunkSectionLayer.values();

  private TerrainMeshReadiness() {}

  static LongCollection expected(LevelRenderer renderer, PortalTerrainGraphAccess graph) {
    return MinecraftRenderAccess.occlusionGraph(renderer).expectedChunks();
  }

  static Iterable<RenderSection> visible(LevelRenderer renderer) {
    return renderer.visibleSections();
  }

  static boolean ready(Minecraft client, RenderSection section, CompiledSectionMesh mesh) {
    if (((SectionMeshTaskAccess) mesh).portalix$cancelled() || ((SceneExtractorAccess) client.levelExtractor).portalix$dirtyTerrain(section.getSectionNode()))
      return false;
    for (var layer : LAYERS)
      if (!mesh.isEmpty(layer)
          && (!mesh.isVertexBufferUploaded(layer) || !mesh.isIndexBufferUploaded(layer))) return false;
    return true;
  }
}
