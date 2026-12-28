package dev.portalix.client.carry;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.mixin.carry.ChestBlockEntityAccessor;
import dev.portalix.client.mixin.carry.ChestLidAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import org.jspecify.annotations.Nullable;

/** Only client-side animation crosses the boundary between the grid and the moving model. */
final class CarriedBlockAnimation {
  private CarriedBlockAnimation() {}

  static void copy(@Nullable BlockEntity from, @Nullable BlockEntity to) {
    if (from == to) return;
    if (from instanceof EnchantingTableBlockEntity source && to instanceof EnchantingTableBlockEntity table) {
      table.time = source.time;
      table.flip = source.flip;
      table.oFlip = source.oFlip;
      table.flipT = source.flipT;
      table.flipA = source.flipA;
      table.open = source.open;
      table.oOpen = source.oOpen;
      table.rot = source.rot;
      table.oRot = source.oRot;
      table.tRot = source.tRot;
    }
  }

  static void swing(CarriedBlock block, BellBlockEntity bell) {
    var direction = block.bellDirection();
    if (direction == null || bell.shaking) return;
    bell.clickDirection = direction;
    bell.ticks = block.bellTicks();
    bell.shaking = true;
  }

  static ChestLidController lid(ChestBlockEntity chest) {
    return ((ChestBlockEntityAccessor) chest).portalix$lid();
  }

  static void copyLid(ChestLidController from, ChestLidController to) {
    var lid = (ChestLidAccessor) to;
    lid.portalix$previousOpenness(from.getOpenness(0));
    lid.portalix$openness(from.getOpenness(1));
  }

  static void tick(CarriedBlock block, @Nullable BlockEntity view) {
    if (view instanceof EnchantingTableBlockEntity table) {
      var pos = BlockPos.containing(block.getBoundingBox().getCenter());
      EnchantingTableBlockEntity.bookAnimationTick(block.level(), pos, block.state(), table);
    }
  }
}
