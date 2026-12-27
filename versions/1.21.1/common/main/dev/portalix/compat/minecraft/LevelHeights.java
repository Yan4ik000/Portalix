package dev.portalix.compat.minecraft;

import net.minecraft.world.level.BlockGetter;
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

  public interface BlockView extends BlockGetter {
    LevelHeightAccessor level();

    @Override
    default int getHeight() {
      return level().getHeight();
    }

    @Override
    default int getMinBuildHeight() {
      return minY(level());
    }
  }
}
