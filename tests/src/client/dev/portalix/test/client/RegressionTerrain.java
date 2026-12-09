package dev.portalix.test.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;

final class RegressionTerrain {
  private RegressionTerrain() {}

  static boolean sectionVisible(LevelRenderer renderer, BlockPos position) {
    return renderer.isSectionCompiledAndVisible(position);
  }
}
