package dev.portalix.client.portal.terrain;

import it.unimi.dsi.fastutil.longs.LongCollection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;

final class TerrainMeshReadiness {
  private TerrainMeshReadiness() {}

  static LongCollection expected(LevelRenderer renderer, PortalTerrainGraphAccess graph) {
    return graph.portalix$expectedChunks();
  }

  static Iterable<RenderSection> visible(LevelRenderer renderer) {
    return renderer.getVisibleSections();
  }

  static boolean ready(Minecraft client, RenderSection section, CompiledSectionMesh mesh) {
    return !section.isDirty();
  }
}
