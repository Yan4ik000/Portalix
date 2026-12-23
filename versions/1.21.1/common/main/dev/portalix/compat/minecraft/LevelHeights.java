package dev.portalix.compat.minecraft;

import net.minecraft.world.level.LevelHeightAccessor;

/** Inclusive bounds of the block rows in a level. */
public final class LevelHeights {
  private LevelHeights() {}

  public static int minY(LevelHeightAccessor level) {
    return level.getMinBuildHeight();
  }

  public static int maxY(LevelHeightAccessor level) {
    return level.getMaxBuildHeight() - 1;
  }
}
