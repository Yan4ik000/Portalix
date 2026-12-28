package dev.portalix.carry;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SideChainPart;
import org.jspecify.annotations.Nullable;

final class CarriedBlockAccess {
  private CarriedBlockAccess() {}

  static void angerPiglins(ServerLevel level, ServerPlayer player) {
    PiglinAi.angerNearbyPiglins(level, player, false);
  }

  static int dataVersion() {
    return SharedConstants.getCurrentVersion().dataVersion().version();
  }

  static int songId(ServerLevel level, JukeboxSong song) {
    return level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).getId(song);
  }

  static CompoundTag save(ServerLevel level, BlockEntity entity) {
    return entity.saveWithFullMetadata(level.registryAccess());
  }

  static @Nullable BlockEntity restore(ServerLevel level, BlockPos pos, BlockState state, CompoundTag tag) {
    return BlockEntity.loadStatic(pos, state, tag, level.registryAccess());
  }

  static BlockState shelfState(ServerLevel level, BlockPos pos, BlockState state) {
    if (!(state.getBlock() instanceof ShelfBlock)) return state;
    // onPlace builds a new chain only when this shelf is not already connected.
    return state.setValue(ShelfBlock.SIDE_CHAIN_PART, SideChainPart.UNCONNECTED)
        .setValue(ShelfBlock.POWERED, level.hasNeighborSignal(pos));
  }

  static void removed(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity entity) {
    state.affectNeighborsAfterRemoval(level, pos, false);
  }

  static void updatePower(ServerLevel level, BlockPos pos, BlockState before) {
    level.neighborChanged(pos, before.getBlock(), null);
  }
}
