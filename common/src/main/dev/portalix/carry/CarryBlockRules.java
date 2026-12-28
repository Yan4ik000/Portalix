package dev.portalix.carry;

import dev.portalix.PortalixMod;
import dev.portalix.portal.placement.FloorProtection;
import dev.portalix.server.PortalServerEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

public final class CarryBlockRules {
  private static final TagKey<Block> BLACKLIST =
      TagKey.create(Registries.BLOCK, PortalixMod.id("carry_blacklist"));
  private static final TagKey<Block> WHITELIST =
      TagKey.create(Registries.BLOCK, PortalixMod.id("carry_whitelist"));
  private static final float MAX_HARDNESS = 5;

  private CarryBlockRules() {}

  // Each menu needs a separate accessor because their intermediary field names differ.
  public interface WorkstationMenu {
    ContainerLevelAccess portalix$workstation();
  }

  static boolean inBounds(ServerLevel level, BlockPos pos) {
    return !level.isOutsideBuildHeight(pos)
        && level.getWorldBorder().isWithinBounds(pos)
        && level.hasChunkAt(pos);
  }

  public static boolean mayModify(ServerPlayer player, ServerLevel level, BlockPos pos) {
    return player.level() == level && player.isAlive() && !player.isSpectator() && player.mayBuild()
        && inBounds(level, pos) && player.mayInteract(level, pos) && level.mayInteract(player, pos);
  }

  public static boolean canGrab(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
    if (!canLiftCell(player, level, pos, state)) return false;
    var direction = partner(state);
    if (direction == null) return true;
    var other = pos.relative(direction);
    if (!inBounds(level, other)) return false;
    var neighbor = level.getBlockState(other);
    return isPartner(state, neighbor) && canLiftCell(player, level, other, neighbor);
  }

  static boolean isPartner(BlockState state, BlockState neighbor) {
    var direction = partner(state);
    if (state.getBlock() instanceof DoorBlock && neighbor != state.cycle(DoorBlock.HALF)) return false;
    return direction != null && neighbor.is(state.getBlock()) && partner(neighbor) == direction.getOpposite()
        && primary(state) != primary(neighbor);
  }

  static @Nullable Direction partner(BlockState state) {
    if (state.getBlock() instanceof DoorBlock) return primary(state) ? Direction.UP : Direction.DOWN;
    if (isBed(state)) return BedBlock.getConnectedDirection(state);
    if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
      return ChestBlock.getConnectedDirection(state);
    return null;
  }

  static boolean primary(BlockState state) {
    if (state.getBlock() instanceof DoorBlock) return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    if (isBed(state)) return state.getValue(BedBlock.PART) == BedPart.FOOT;
    return !(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) != ChestType.RIGHT;
  }

  private static boolean isBed(BlockState state) {
    return state.hasProperty(BedBlock.PART) && state.hasProperty(BedBlock.FACING)
        && state.hasProperty(BedBlock.OCCUPIED);
  }

  private static boolean canLiftCell(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
    if (!mayModify(player, level, pos) || level.getBlockState(pos) != state
        || state.isAir() || !state.getFluidState().isEmpty() || state.is(BLACKLIST)
        || FloorProtection.blocks(level, player, pos, Direction.UP) || PortalServerEvents.portalOccupies(level, pos))
      return false;
    float hardness = state.getDestroySpeed(level, pos);
    if (hardness < 0 || hardness > MAX_HARDNESS || state.getBlock() instanceof InfestedBlock
        || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !(state.getBlock() instanceof DoorBlock)
        || state.hasProperty(BedBlock.PART) && (!isBed(state) || state.getValue(BedBlock.OCCUPIED)))
      return false;

    for (var viewer : level.players()) {
      if (viewer.containerMenu instanceof WorkstationMenu menu
          && menu.portalix$workstation().evaluate((world, cell) -> world == level && cell.equals(pos), false))
        return false;
    }
    // Block entities opt in: a large collision box alone must never expose a spawner or a vault.
    if (state.hasBlockEntity()) return state.is(WHITELIST) && CarriedBlockData.canMove(player, level, pos);
    if (state.getRenderShape() != RenderShape.MODEL) return false;
    if (state.is(WHITELIST)) return true;
    var shape = state.getCollisionShape(level, pos);
    if (shape.isEmpty()) return false;
    var bounds = shape.bounds();
    return bounds.getXsize() >= .5 && bounds.getYsize() >= .5 && bounds.getZsize() >= .5;
  }

  public static boolean canReplace(ServerLevel level, BlockPos pos) {
    if (!inBounds(level, pos) || PortalServerEvents.portalOccupies(level, pos)) return false;
    var state = level.getBlockState(pos);
    return state.isAir() || state.canBeReplaced() && !state.hasBlockEntity()
        && state.getFluidState().isEmpty() && state.getDestroySpeed(level, pos) >= 0
        && state.getCollisionShape(level, pos).isEmpty();
  }

  public static boolean canPlace(ServerLevel level, BlockPos pos, BlockState state) {
    return canReplace(level, pos) && fits(level, pos, state, null);
  }

  static boolean fits(ServerLevel level, BlockPos pos, BlockState state, @Nullable CarriedBlock moving) {
    var shape = state.getCollisionShape(level, pos, CollisionContext.empty());
    if (!level.isUnobstructed(moving, shape.move(pos.getX(), pos.getY(), pos.getZ()))) return false;
    if (state.getBlock() instanceof DoorBlock && !primary(state)) return true;
    var below = pos.below();
    return Block.isFaceFull(level.getBlockState(below).getCollisionShape(level, below), Direction.UP)
        && state.canSurvive(level, pos);
  }
}
