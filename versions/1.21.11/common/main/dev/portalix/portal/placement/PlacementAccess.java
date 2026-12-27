package dev.portalix.portal.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.MossyCarpetBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;

final class PlacementAccess {
  static final int CLEARANCE_UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

  private PlacementAccess() {}

  static GameType gameMode(ServerPlayer player) {
    return player.gameMode();
  }

  static boolean occludesFace(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
    return Block.isShapeFullBlock(state.getFaceOcclusionShape(face));
  }

  static boolean isVegetation(Block block) {
    return block instanceof VegetationBlock || block instanceof HangingMossBlock || block instanceof MossyCarpetBlock;
  }

  static void updateNeighbors(ServerLevel level, BlockPos pos, BlockState state) {
    state.affectNeighborsAfterRemoval(level, pos, false);
    level.updateNeighborsAt(pos, state.getBlock());
  }
}
