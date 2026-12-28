package dev.portalix.client.compat.sodium.v08;

import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public interface SharedSodiumTerrain {
  void portalix$prepareView(LevelRenderer renderer, Camera camera, Viewport viewport,
      FogParameters fog, boolean spectator);

  void portalix$prepareShadow(Runnable prepare);

  void portalix$exchangePrimary(LevelRenderer renderer);

  void portalix$releaseView(LevelRenderer renderer);

  void portalix$invalidateViews();

  void portalix$queueSort(SodiumViewSortTask task);

  boolean portalix$primaryOccluderReady(SodiumViewCamera camera, BlockPos wall);

  boolean portalix$meshesReady(LevelRenderer renderer, SodiumViewCamera camera);

  boolean portalix$occludes(SodiumViewCamera camera, AABB bounds);
}
