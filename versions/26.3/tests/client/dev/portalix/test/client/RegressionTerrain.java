package dev.portalix.test.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;

final class RegressionTerrain {
  private RegressionTerrain() {}

  static boolean sectionVisible(LevelRenderer renderer, BlockPos position) {
    var client = Minecraft.getInstance();
    return renderer.isSectionCompiledAndVisible(position,
        Util.toMillis(client.options.chunkSectionFadeInTime().get()));
  }
}
