package dev.portalix.carry;

import dev.portalix.mixin.carry.FurnaceAccessor;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

final class CarriedBlockAccess {
  private static final String LIT_DURATION = "portalix:lit_duration";

  private CarriedBlockAccess() {}

  static void angerPiglins(ServerLevel level, ServerPlayer player) {
    PiglinAi.angerNearbyPiglins(player, false);
  }

  static int dataVersion() {
    return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
  }

  static int songId(ServerLevel level, JukeboxSong song) {
    return level.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG).getId(song);
  }

  static CompoundTag save(ServerLevel level, BlockEntity entity) {
    var tag = entity.saveWithFullMetadata(level.registryAccess());
    // Vanilla infers the duration from the next fuel stack, which may already be empty.
    if (entity instanceof FurnaceAccessor furnace) tag.putInt(LIT_DURATION, furnace.portalix$litDuration());
    return tag;
  }

  static @Nullable BlockEntity restore(ServerLevel level, BlockPos pos, BlockState state, CompoundTag tag) {
    var entity = BlockEntity.loadStatic(pos, state, tag, level.registryAccess());
    if (entity instanceof FurnaceAccessor furnace && tag.contains(LIT_DURATION))
      furnace.portalix$setLitDuration(tag.getInt(LIT_DURATION));
    return entity;
  }

  static BlockState shelfState(ServerLevel level, BlockPos pos, BlockState state) {
    return state;
  }

  static void removed(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity entity) {
    // JukeboxBlock.onRemove normally ejects the disc and stops playback together.
    if (entity instanceof JukeboxBlockEntity jukebox) jukebox.getSongPlayer().stop(level, state);
  }

  static void updatePower(ServerLevel level, BlockPos pos, BlockState before) {
    level.neighborChanged(pos, before.getBlock(), pos.below());
  }
}
