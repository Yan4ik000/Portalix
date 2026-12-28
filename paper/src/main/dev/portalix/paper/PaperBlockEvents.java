package dev.portalix.paper;

import dev.portalix.compat.minecraft.ItemDrops;
import dev.portalix.platform.PortalPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.block.CraftBlockStates;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockBreakEvent;
import org.jspecify.annotations.Nullable;

final class PaperBlockEvents {
  private PaperBlockEvents() {}

  static boolean canLift(ServerLevel level, ServerPlayer player, BlockPos pos) {
    return new BlockBreakEvent(CraftBlock.at(level, pos), player.getBukkitEntity()).callEvent();
  }

  static PortalPlatform.@Nullable ClearanceDrops clearance(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    var event = new BlockBreakEvent(CraftBlock.at(level, pos), player.getBukkitEntity());
    if (!player.hasInfiniteMaterials())
      event.setExpToDrop(state.getBlock().getExpDrop(state, level, pos, ItemStack.EMPTY, true));
    if (!event.callEvent()) return null;
    boolean dropItems = event.isDropItems();
    int experience = event.getExpToDrop();
    return new PortalPlatform.ClearanceDrops(dropItems, drops -> {
      if (dropItems) publish(level, player, pos, state, null, drops);
      state.getBlock().popExperience(level, pos, experience, player);
    });
  }

  static void drop(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
      @Nullable BlockEntity entity, List<ItemStack> drops) {
    int experience = state.getBlock().getExpDrop(state, level, pos, ItemStack.EMPTY, true);
    publish(level, player, pos, state, entity, drops);
    state.getBlock().popExperience(level, pos, experience, player);
  }

  private static void publish(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
      @Nullable BlockEntity entity, List<ItemStack> drops) {
    var previous = level.captureDrops;
    var items = new ArrayList<ItemEntity>();
    level.captureDrops = items;
    try {
      drops.forEach(stack -> Block.popResource(level, pos, stack));
    } finally {
      level.captureDrops = previous;
    }
    var snapshot = CraftBlockStates.getBlockState(level.getWorld(), pos, state, entity);
    CraftEventFactory.handleBlockDropItemEvent(CraftBlock.at(level, pos), snapshot, player, items);
    ItemDrops.afterBreak(level, pos, state, player, false);
  }

  static boolean place(ServerLevel level, ServerPlayer player, BooleanSupplier write) {
    var capturedEntities = PaperBlockCapture.blockEntities(level);
    if (level.captureBlockStates || level.captureTreeGeneration
        || !level.capturedBlockStates.isEmpty() || !capturedEntities.isEmpty()) return false;
    List<CraftBlockState> changes = List.of();
    List<BlockEntity> tiles;
    var drops = new ArrayList<ItemEntity>();
    boolean accepted = false;
    try {
      var previous = level.captureDrops;
      level.captureDrops = drops;
      level.captureBlockStates = true;
      try {
        if (!write.getAsBoolean()) return false;
      } finally {
        level.captureBlockStates = false;
        level.captureDrops = previous;
      }
      changes = List.copyOf(level.capturedBlockStates.values());
      level.capturedBlockStates.clear();
      if (changes.isEmpty()) return false;
      // Paper resolves getBlockEntity through this map while listeners inspect staged inventories.
      tiles = List.copyOf(capturedEntities);
      var event = PaperPlacement.event(level, player, changes);
      accepted = !event.isCancelled() && event.canBuild();
    } finally {
      level.capturedBlockStates.clear();
      capturedEntities.clear();
      if (!accepted && !changes.isEmpty()) PaperBlockCapture.restore(level, changes);
    }
    if (!accepted) return false;
    tiles.forEach(level::setBlockEntity);
    drops.forEach(level::addFreshEntity);
    for (var change : changes) {
      var cell = change.getPosition();
      var state = level.getBlockState(cell);
      // Paper already ran onPlace for containers while capturing both halves.
      if (!(state.getBlock() instanceof BaseEntityBlock))
        state.onPlace(level, cell, change.getHandle(), false);
      level.notifyAndUpdatePhysics(cell, null, change.getHandle(), state, level.getBlockState(cell),
          PaperPlacement.flags(change), Block.UPDATE_LIMIT);
    }
    return true;
  }
}
