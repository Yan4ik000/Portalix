package dev.portalix.client.compat.sodium.v08;

import dev.portalix.client.compat.sodium.SodiumRegionDraws;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.LevelRenderer;

public interface SodiumRegionViews extends SodiumRegionDraws.Access {
  void portalix$releaseView(LevelRenderer renderer);

  void portalix$invalidateAll(TerrainRenderPass pass);
}
