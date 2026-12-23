package dev.portalix.neoforge;

import dev.portalix.mixin.traversal.EntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

final class NeoForgePortalAccess {
  private NeoForgePortalAccess() {}

  static boolean beforeBlockBreak(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    return !NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, pos, state, player)).isCanceled();
  }

  static boolean refreshPlayerFluids(ServerPlayer player) {
    var fluids = player.getFluidInteraction();
    ((EntityAccessor) player).portalix$wasEyeInWater(
        fluids.isEyeInFluidMatching(player, (entity, type, height) -> type.getIsWaterLike()));
    fluids.update(player, type -> false);
    return fluids.isInFluidMatching(player, (entity, type, height) -> type.getIsWaterLike());
  }
}
