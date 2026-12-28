package dev.portalix.paper;

import java.util.Collection;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.bukkit.craftbukkit.block.CraftBlockState;

final class PaperBlockCapture {
  private PaperBlockCapture() {}

  static Collection<BlockEntity> blockEntities(ServerLevel level) {
    return level.capturedBlockEntities.values();
  }

  static void restore(ServerLevel level, List<CraftBlockState> changes) {
    // Captured changes have not registered their points of interest yet.
    for (var change : changes.reversed()) change.revertPlace(true);
  }
}
