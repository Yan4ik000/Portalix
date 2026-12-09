package dev.portalix.client.portal.terrain;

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
    return graph.portalix$expectedChunks();
  }

  static Iterable<RenderSection> visible(LevelRenderer renderer) {
    return renderer.getVisibleSections();
  }

  static boolean ready(Minecraft client, RenderSection section, CompiledSectionMesh mesh) {
    if (((SectionMeshTaskAccess) mesh).portalix$cancelled() || section.isDirty())
      return false;
    for (var layer : LAYERS)
      if (!mesh.isEmpty(layer)
          && (!mesh.isVertexBufferUploaded(layer) || !mesh.isIndexBufferUploaded(layer))) return false;
    return true;
  }
}
