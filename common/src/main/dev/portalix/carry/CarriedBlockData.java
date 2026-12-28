package dev.portalix.carry;

import dev.portalix.network.carry.CarrySongPayload;
import dev.portalix.platform.PortalPlatform;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CarriedBlockData {
  private static final CarriedBlockData EMPTY = new CarriedBlockData(new CompoundTag());
  private static final int CLIENT_UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE;
  private final CompoundTag tag;

  private CarriedBlockData(CompoundTag tag) {
    this.tag = tag;
  }

  public static @Nullable CarriedBlockData capture(ServerLevel level, BlockPos pos, BlockState state) {
    if (level.getBlockState(pos) != state) return null;
    if (!state.hasBlockEntity()) return EMPTY;
    var entity = level.getBlockEntity(pos);
    if (entity == null || entity.isRemoved()) return null;
    var data = new CarriedBlockData(CarriedBlockAccess.save(level, entity));
    var copy = data.restore(level, pos, state);
    if (copy == null) return null;
    if (entity instanceof LecternBlockEntity source && copy instanceof LecternBlockEntity restored
        && !ItemStack.matches(source.getBook(), restored.getBook())) return null;
    if (entity instanceof Container source && copy instanceof Container restored) {
      if (source.getContainerSize() != restored.getContainerSize()) return null;
      for (int slot = 0; slot < source.getContainerSize(); slot++) {
        if (!ItemStack.matches(source.getItem(slot), restored.getItem(slot))) return null;
      }
    }
    return data;
  }

  static boolean canMove(ServerPlayer player, ServerLevel level, BlockPos pos) {
    var entity = level.getBlockEntity(pos);
    if (entity == null || entity.isRemoved()
        || entity instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null
        || entity instanceof BaseContainerBlockEntity container && !container.canOpen(player)
        || entity instanceof ChestBlockEntity && ChestBlockEntity.getOpenCount(level, pos) > 0
        || entity instanceof ShulkerBoxBlockEntity box && !box.isClosed()) return false;
    // Spectators can have a live menu without incrementing the opener count.
    for (var viewer : level.players()) {
      var menu = viewer.containerMenu;
      if (menu == viewer.inventoryMenu) continue;
      if (entity instanceof LecternBlockEntity lectern && menu instanceof LecternMenu books
          && books.getBook() == lectern.getBook()) return false;
      if (!(entity instanceof Container inventory)) continue;
      for (var slot : menu.slots) {
        if (slot.container == inventory
            || slot.container instanceof CompoundContainer pair && pair.contains(inventory)) return false;
      }
    }
    return true;
  }

  static boolean remove(ServerLevel level, CarriedBlock block, CarriedBlockData[] data, ServerPlayer player) {
    var changes = new Change[block.parts()];
    for (int i = 0; i < changes.length; i++) {
      var pos = block.cell(block.origin(), i);
      var state = block.state(i);
      if (level.getBlockState(pos) != state) return false;
      var entity = level.getBlockEntity(pos);
      if (state.hasBlockEntity() && (entity == null
          || !data[i].tag.equals(CarriedBlockAccess.save(level, entity)))) return false;
      changes[i] = new Change(pos, state, entity, Blocks.AIR.defaultBlockState(), null);
    }
    int delay = activationDelay(level, block.origin(), block.state());
    if (!write(level, changes)) return false;
    if (delay >= 0) {
      // Remove only after a successful lift. A replacement of the same type would inherit the tick.
      level.getBlockTicks().clearArea(new BoundingBox(block.origin()));
      block.activationDelay = delay;
    }
    updateNeighbors(level, changes);
    if (block.state().is(BlockTags.GUARDED_BY_PIGLINS)) CarriedBlockAccess.angerPiglins(level, player);
    for (var change : changes) {
      level.gameEvent(GameEvent.BLOCK_DESTROY, change.pos, GameEvent.Context.of(player, change.before));
      PortalPlatform.INSTANCE.afterBlockBreak(level, player, change.pos, change.before, change.original);
    }
    return true;
  }

  private static int activationDelay(ServerLevel level, BlockPos pos, BlockState state) {
    var type = state.getBlock();
    if (!(type instanceof DispenserBlock || type instanceof CrafterBlock)) return -1;
    if (level.getBlockTicks().willTickThisTick(pos, type)) return 0;
    if (!(level.getChunkAt(pos).getBlockTicks() instanceof LevelChunkTicks<Block> ticks)) return -1;
    return ticks.getAll().filter(tick -> tick.type() == type && tick.pos().equals(pos))
        .mapToInt(tick -> (int) Math.max(0, tick.triggerTick() - level.getGameTime())).findFirst().orElse(-1);
  }

  static boolean place(ServerLevel level, CarriedBlock block, BlockPos base, CarriedBlockData[] data,
      ServerPlayer player) {
    var changes = new Change[block.parts()];
    for (int i = 0; i < changes.length; i++) {
      var pos = block.cell(base, i);
      var placed = placementState(level, pos, block, i, false);
      if (placed == null) return false;
      var entity = placed.hasBlockEntity() ? data[i].restore(level, pos, placed) : null;
      if (placed.hasBlockEntity() && entity == null) return false;
      changes[i] = new Change(pos, level.getBlockState(pos), null, placed, entity);
    }
    if (!PortalPlatform.INSTANCE.placeBlocks(level, player, () -> write(level, changes))) return false;
    // Queue the original pulse before notifying neighbors. Vanilla coalesces ticks for one cell and type.
    if (block.activationDelay >= 0 && level.getBlockState(base).is(block.state().getBlock()))
      level.scheduleTick(base, block.state().getBlock(), block.activationDelay);
    updateNeighbors(level, changes);
    for (var change : changes)
      level.gameEvent(GameEvent.BLOCK_PLACE, change.pos, GameEvent.Context.of(player, change.after));
    return true;
  }

  static @Nullable BlockState placementState(ServerLevel level, BlockPos pos, CarriedBlock block,
      int part, boolean preview) {
    if (!CarryBlockRules.canReplace(level, pos)) return null;
    var state = poweredState(level, pos, block.state(part));
    var type = state.getBlock();
    // Pairs would see their other half missing. During a search only reconnect shapes
    // that affect fit or support. Other updateShape methods can queue real world ticks.
    if (block.parts() == 1 && (!preview || type instanceof BellBlock || type instanceof ChestBlock
        || type instanceof CrossCollisionBlock || type instanceof FenceGateBlock
        || type instanceof StairBlock || type instanceof WallBlock)) {
      var placed = Block.updateFromNeighbourShapes(state, level, pos);
      // Powder next to water becomes concrete. A block entity, however, cannot change type.
      if (placed.isAir() || !placed.is(type) && (state.hasBlockEntity() || placed.hasBlockEntity())) return null;
      state = placed;
    }
    return CarryBlockRules.fits(level, pos, state, block) ? state : null;
  }

  private static BlockState poweredState(ServerLevel level, BlockPos pos, BlockState state) {
    // Test the final shape of doors and gates before committing either cell.
    if (state.hasProperty(BlockStateProperties.OPEN) && state.hasProperty(BlockStateProperties.POWERED)) {
      boolean powered = level.hasNeighborSignal(pos) || state.getBlock() instanceof DoorBlock
          && level.hasNeighborSignal(pos.relative(CarryBlockRules.partner(state)));
      if (powered != state.getValue(BlockStateProperties.POWERED))
        return state.setValue(BlockStateProperties.POWERED, powered).setValue(BlockStateProperties.OPEN, powered);
    }
    // A page-turn pulse ends on a scheduled tick at the old position.
    if (state.getBlock() instanceof LecternBlock) return state.setValue(LecternBlock.POWERED, false);
    return CarriedBlockAccess.shelfState(level, pos, state);
  }

  private record Change(BlockPos pos, BlockState before, @Nullable BlockEntity original,
      BlockState after, @Nullable BlockEntity replacement) {
    boolean write(ServerLevel level) {
      if (level.getBlockState(pos) != before) return false;
      // On 1.21.1 onRemove drops inventories even with UPDATE_SUPPRESS_DROPS.
      if (original != null) {
        level.getChunkAt(pos).removeBlockEntity(pos);
        if (!original.isRemoved()) return false;
      }
      if (!level.setBlock(pos, after, CLIENT_UPDATE | Block.UPDATE_KNOWN_SHAPE)) {
        if (original != null) level.setBlockEntity(original);
        return false;
      }
      var actual = level.getBlockState(pos);
      // A successful onPlace can consume the block immediately, e.g. a golem's head.
      if (!actual.is(after.getBlock())) return original == null && replacement == null && !after.isAir();
      if (replacement != null) {
        // onPlace can already have updated the hopper's powered state.
        if (actual != after) replacement.setBlockState(actual);
        level.setBlockEntity(replacement);
        if (level.getBlockEntity(pos) != replacement) {
          undo(level);
          return false;
        }
      }
      return true;
    }

    void undo(ServerLevel level) {
      if (replacement != null) level.getChunkAt(pos).removeBlockEntity(pos);
      level.setBlock(pos, before, CLIENT_UPDATE | Block.UPDATE_KNOWN_SHAPE);
      if (original != null) level.setBlockEntity(original);
    }
  }

  private static boolean write(ServerLevel level, Change[] changes) {
    // Both halves and their inventories must be in place before any neighbor sees the change.
    for (int i = 0; i < changes.length; i++) {
      if (!changes[i].write(level)) {
        for (int j = i - 1; j >= 0; j--) changes[j].undo(level);
        return false;
      }
    }
    return true;
  }

  private static void updateNeighbors(ServerLevel level, Change[] changes) {
    for (var change : changes) {
      var pos = change.pos;
      var before = change.before;
      if (!level.getBlockState(pos).is(change.after.getBlock())) continue;
      CarriedBlockAccess.removed(level, pos, before, change.original);
      if (before.hasAnalogOutputSignal()) level.updateNeighbourForOutputSignal(pos, before.getBlock());
      if (change.replacement instanceof JukeboxBlockEntity jukebox) {
        // Reinserting the disc would reset the song timer and extend the redstone signal.
        var playback = jukebox.getSongPlayer();
        var song = playback.getSong();
        if (song != null) {
          var resume = new CarrySongPayload(pos, CarriedBlockAccess.songId(level, song), playback.getTicksSinceSongStarted());
          level.getServer().getPlayerList().broadcast(null, pos.getX(), pos.getY(), pos.getZ(), 64,
              level.dimension(), new ClientboundCustomPayloadPacket(resume));
        }
      }
      if (change.replacement != null) {
        change.replacement.setChanged();
      } else if (change.after.hasAnalogOutputSignal()) {
        level.updateNeighbourForOutputSignal(pos, change.after.getBlock());
      }
      if (change.after.hasProperty(BlockStateProperties.POWERED)
          || change.after.hasProperty(BlockStateProperties.TRIGGERED))
        CarriedBlockAccess.updatePower(level, pos, before);
      level.updateNeighborsAt(pos, before.getBlock());
      before.updateIndirectNeighbourShapes(level, pos, CLIENT_UPDATE);
      // An adjacent half can change our own state during the notifications above.
      var current = level.getBlockState(pos);
      current.updateNeighbourShapes(level, pos, CLIENT_UPDATE);
      current.updateIndirectNeighbourShapes(level, pos, CLIENT_UPDATE);
    }
  }

  @Nullable BlockEntity restore(ServerLevel level, BlockPos pos, BlockState state) {
    return restore(level, pos, state, false);
  }

  private @Nullable BlockEntity restore(ServerLevel level, BlockPos pos, BlockState state, boolean loading) {
    var entity = CarriedBlockAccess.restore(level, pos, state, tag);
    if (entity == null || !entity.isValidBlockState(state)) return null;
    // Loading can silently skip unknown slots or components, even when the block entity exists.
    var expected = tag.copy();
    expected.putInt("x", pos.getX());
    expected.putInt("y", pos.getY());
    expected.putInt("z", pos.getZ());
    var actual = CarriedBlockAccess.save(level, entity);
    if (entity instanceof LecternBlockEntity lectern && IntTag.valueOf(0).equals(expected.get("Page"))
        && IntTag.valueOf(-1).equals(actual.get("Page"))) {
      // setBook starts at page 0. Vanilla clamps it to pageCount - 1 when reading an empty book.
      var writable = lectern.getBook().get(DataComponents.WRITABLE_BOOK_CONTENT);
      var written = lectern.getBook().get(DataComponents.WRITTEN_BOOK_CONTENT);
      if (writable != null && writable.pages().isEmpty() || written != null && written.pages().isEmpty())
        expected.putInt("Page", -1);
    }
    return expected.equals(actual) || loading && CarriedBlockStorage.preserved(expected, actual) ? entity : null;
  }

  static void drop(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
      @Nullable BlockEntity entity) {
    if (entity instanceof ShulkerBoxBlockEntity || entity instanceof BeehiveBlockEntity) {
      var stack = new ItemStack(state.getBlock());
      stack.applyComponents(entity.collectComponents());
      if (entity instanceof BeehiveBlockEntity)
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BeehiveBlock.HONEY_LEVEL, state));
      if (entity instanceof ShulkerBoxBlockEntity box && !box.isEmpty()
          || entity instanceof BeehiveBlockEntity hive && hive.getOccupantCount() > 0) {
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
      } else {
        PortalPlatform.INSTANCE.publishBlockDrops(level, player, pos, state, entity, List.of(stack));
      }
      return;
    }
    // Block drops obey the game rule. Vanilla spills the inventory independently.
    if (entity instanceof Container inventory) Containers.dropContents(level, pos, inventory);
    else if (entity instanceof LecternBlockEntity lectern)
      Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), lectern.getBook());
    if (entity instanceof AbstractFurnaceBlockEntity furnace)
      furnace.getRecipesToAwardAndPopExperience(level, Vec3.atCenterOf(pos));
    // Vanilla loot tables choose the lower half of a door and the head of a bed.
    var drops = Block.getDrops(state, level, pos, entity, player, ItemStack.EMPTY);
    PortalPlatform.INSTANCE.publishBlockDrops(level, player, pos, state, entity, drops);
  }

  public CompoundTag save() {
    return tag.copy();
  }

  static @Nullable CarriedBlockData load(ServerLevel level, BlockPos pos, BlockState state, CompoundTag tag,
      int version) {
    if (!state.hasBlockEntity()) return tag.isEmpty() ? EMPTY : null;
    if (tag.isEmpty()) return null;
    // In 1.21.1 an empty component map was omitted. Later versions always write it.
    // For ambiguous old data, prefer the current format if it preserves every item.
    if (version < 0 && tag.contains("components")) {
      var original = new CarriedBlockData(tag.copy());
      var entity = original.restore(level, pos, state, true);
      if (entity != null) return new CarriedBlockData(CarriedBlockAccess.save(level, entity));
    }
    var data = new CarriedBlockData(CarriedBlockStorage.upgradeBlockEntity(tag, version));
    var entity = data.restore(level, pos, state, true);
    return entity == null ? null : new CarriedBlockData(CarriedBlockAccess.save(level, entity));
  }
}
