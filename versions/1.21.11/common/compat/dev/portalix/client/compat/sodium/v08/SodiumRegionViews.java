package dev.portalix.client.compat.sodium.v08;

import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.LevelRenderer;

public interface SodiumRegionViews {
  void portalix$releaseView(LevelRenderer renderer);

  void portalix$invalidateAll(TerrainRenderPass pass);
}
