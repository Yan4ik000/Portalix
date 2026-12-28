package dev.portalix.paper;

import java.util.Collection;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.bukkit.craftbukkit.block.CraftBlockState;

final class PaperBlockCapture {
  private PaperBlockCapture() {}

  static Collection<BlockEntity> blockEntities(ServerLevel level) {
    return level.capturedTileEntities.values();
  }

  static void restore(ServerLevel level, List<CraftBlockState> changes) {
    boolean preventPoi = level.preventPoiUpdated;
    boolean canceled = level.isBlockPlaceCancelled;
    level.preventPoiUpdated = true;
    // Paper skips onRemove while reverting a place event so an inventory cannot spill twice.
    level.isBlockPlaceCancelled = true;
    try {
      for (var change : changes.reversed()) change.update(true, false);
    } finally {
      level.isBlockPlaceCancelled = canceled;
      level.preventPoiUpdated = preventPoi;
    }
  }
}
