package dev.portalix.client.compat.sodium;

import dev.portalix.compat.java.ScopedValue;
import it.unimi.dsi.fastutil.longs.LongCollection;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.ChunkPos;

public interface SharedSodiumTerrain {
  ScopedValue<LongCollection> RELEASED_CHUNKS = ScopedValue.newInstance();

  static boolean geometryReleased(RenderSection section) {
    return RELEASED_CHUNKS.isBound()
        && RELEASED_CHUNKS.get().contains(ChunkPos.pack(section.getChunkX(), section.getChunkZ()));
  }

  void portalix$unloadChunks(LongCollection chunks, ChunkTracker.ChunkEventHandler unload,
      Consumer<ChunkTracker.ChunkEventHandler> dispatch);

  void portalix$portalView(Camera camera, Viewport viewport, FogParameters fog, boolean culling);

  void portalix$restorePrimary();

  void portalix$releaseView(LevelRenderer renderer);

  void portalix$queueSort(SodiumViewSortTask task);

  void portalix$queueShadowView();

  void portalix$exchangePrimary(LevelRenderer renderer);
}
