package dev.portalix.paper;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockPlaceEvent;

final class PaperPlacement {
  private PaperPlacement() {}

  static BlockPlaceEvent event(ServerLevel level, ServerPlayer player, List<CraftBlockState> changes) {
    var first = changes.getFirst();
    var pos = first.getPosition();
    return changes.size() == 1
        ? CraftEventFactory.callBlockPlaceEvent(level, player, InteractionHand.MAIN_HAND, first, pos)
        : CraftEventFactory.callBlockMultiPlaceEvent(level, player, InteractionHand.MAIN_HAND,
            new ArrayList<>(changes), pos);
  }

  static int flags(CraftBlockState change) {
    return change.getFlags();
  }
}
