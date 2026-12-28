package dev.portalix.client.compat.sodium.v08;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public interface SodiumPrimaryView {
  void portalix$restorePrimary();

  void portalix$exchangePrimary(LevelRenderer renderer);

  boolean portalix$primaryOccluderReady(SodiumViewCamera camera, BlockPos wall);

  boolean portalix$meshesReady(LevelRenderer renderer, SodiumViewCamera camera);

  boolean portalix$primaryOccludes(SodiumViewCamera camera, AABB bounds);

  void portalix$releaseView(LevelRenderer renderer);

  void portalix$retargetView(LevelRenderer renderer);

  void portalix$invalidateOcclusion();

  void portalix$queueSort(SodiumViewSortTask task);
}
