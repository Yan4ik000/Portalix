package dev.portalix.portal.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

final class PlacementAccess {
  static final int CLEARANCE_UPDATE_FLAGS =
      Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

  private PlacementAccess() {}

  static GameType gameMode(ServerPlayer player) {
    return player.gameMode.getGameModeForPlayer();
  }

  static boolean occludesFace(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
    return state.canOcclude() && Block.isShapeFullBlock(state.getFaceOcclusionShape(level, pos, face));
  }

  static boolean isVegetation(Block block) {
    return block instanceof BushBlock;
  }

  static void updateNeighbors(ServerLevel level, BlockPos pos, BlockState state) {
    level.updateNeighborsAt(pos, state.getBlock());
  }
}
