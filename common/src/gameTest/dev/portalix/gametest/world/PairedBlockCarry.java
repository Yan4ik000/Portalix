package dev.portalix.gametest.world;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.gametest.Course;
import dev.portalix.network.gun.GunCommand;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class PairedBlockCarry {
  private final Course c;

  PairedBlockCarry(Arena arena) {
    c = arena.c;
  }

  void run() {
    var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
    var bed = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof BedBlock).findFirst().orElseThrow()
        .defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
    var door = Blocks.OAK_DOOR.defaultBlockState();
    ledge(chest);
    ledge(chest.rotate(Rotation.CLOCKWISE_180));
    doorLanding(false);
    doorLanding(true);
    dropOnSlabs(bed, door);
    for (boolean second : new boolean[]{false, true}) {
      move("chest", chest.setValue(ChestBlock.TYPE, ChestType.LEFT),
          chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), Direction.EAST, second);
      move("bed", bed.setValue(BedBlock.PART, BedPart.FOOT),
          bed.setValue(BedBlock.PART, BedPart.HEAD), Direction.EAST, second);
      move("door", door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER),
          door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Direction.UP, second);
    }
  }

  private void dropOnSlabs(BlockState bed, BlockState door) {
    c.label("Recover one bed and one door after landing on bottom slabs");
    var lower = new BlockPos(28, 80, 2);
    var foot = lower.east(3);
    var area = new AABB(lower).minmax(new AABB(foot.east().above(2))).inflate(2);
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    c.teleport(30, 80, -2, 0, 15);
    try {
      c.server(p -> {
        var level = p.level();
        level.setBlock(lower, door, flags);
        level.setBlock(lower.above(), door.cycle(DoorBlock.HALF), flags);
        level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), flags);
        level.setBlock(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD), flags);
        for (var base : List.of(lower, foot)) {
          var block = CarriedBlock.prepare(p, base);
          c.check(block != null && block.lift(p), "Lift the pair at " + base);
          block.setPos(block.position().add(0, 1, 0));
        }
        for (var pos : List.of(lower, foot, foot.east())) level.setBlockAndUpdate(pos, Blocks.STONE_SLAB.defaultBlockState());
      });
      c.await("Both pairs finish falling", 40, () -> c.readServer(p ->
          p.level().getEntitiesOfClass(CarriedBlock.class, area).isEmpty()));
      c.server(p -> {
        var items = p.level().getEntitiesOfClass(ItemEntity.class, area);
        for (var state : List.of(door, bed)) {
          int count = items.stream().map(ItemEntity::getItem).filter(stack -> stack.is(state.getBlock().asItem()))
              .mapToInt(ItemStack::getCount).sum();
          c.check(count == 1, "Exactly one item for both halves of " + state.getBlock());
        }
      });
    } finally {
      c.server(p -> {
        var level = p.level();
        for (var pos : List.of(lower, lower.above(), foot, foot.east()))
          level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
        for (var entity : level.getEntities(p, area))
          if (entity instanceof ItemEntity || entity instanceof CarriedBlock) entity.discard();
      });
    }
  }

  private void doorLanding(boolean ledge) {
    c.label(ledge ? "Slide the door diagonally past a fence post" : "Choose the nearest door panel");
    var source = new BlockPos(28, 80, 1);
    var edge = source.east(3);
    var target = ledge ? edge : edge.west();
    var lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    c.teleport(32, 80, -2, 0, 15);
    try {
      int id = c.readServer(p -> {
        var level = p.level();
        if (ledge) {
          level.removeBlock(edge.west().below(), false);
          level.removeBlock(edge.west().north().below(), false);
          level.setBlockAndUpdate(edge.north(), Blocks.OAK_FENCE.defaultBlockState());
        }
        level.setBlock(source, lower, flags);
        level.setBlock(source.above(), lower.cycle(DoorBlock.HALF), flags);
        var door = CarriedBlock.prepare(p, source);
        c.check(door != null && door.lift(p), "Lift the door");
        door.setPos(Vec3.atLowerCornerOf(edge).add(.10, .5, .05));
        return door.getId();
      });
      c.await("Door settles on the nearest reachable support", 40, () -> c.readServer(p ->
          p.level().getEntity(id) == null && p.level().getBlockState(target) == lower
              && p.level().getBlockState(target.above()) == lower.cycle(DoorBlock.HALF)));
    } finally {
      c.server(p -> {
        var level = p.level();
        for (var pos : List.of(source, edge, edge.west(), edge.north())) {
          level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
          level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), flags);
        }
        if (ledge) {
          level.setBlockAndUpdate(edge.west().below(), Blocks.STONE.defaultBlockState());
          level.setBlockAndUpdate(edge.west().north().below(), Blocks.STONE.defaultBlockState());
        }
      });
    }
  }

  private void ledge(BlockState chest) {
    c.label("Catch either half of a double chest on a ledge");
    var edge = new BlockPos(31, 80, 1);
    var gap = edge.east().below();
    var left = chest.getValue(ChestBlock.FACING) == Direction.NORTH ? edge : edge.east();
    var right = left.equals(edge) ? edge.east() : edge;
    c.teleport(32, 80, -2, 0, 15);
    try {
      int id = c.readServer(p -> {
        var level = p.level();
        level.removeBlock(gap, false);
        level.setBlock(left, chest.setValue(ChestBlock.TYPE, ChestType.LEFT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(right, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        var block = CarriedBlock.prepare(p, left);
        c.check(block != null && block.lift(p), "Lift the chest over the ledge");
        block.setPos(block.position().add(0, .5, 0));
        return block.getId();
      });
      c.await("Both halves slide onto the two supported cells", 40, () -> c.readServer(p ->
          p.level().getEntity(id) == null && p.level().getBlockState(edge.west()).is(Blocks.CHEST)
              && p.level().getBlockState(edge).is(Blocks.CHEST)));
    } finally {
      c.server(p -> {
        for (var pos : List.of(edge.west(), edge, edge.east()))
          p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        p.level().setBlockAndUpdate(gap, Blocks.STONE.defaultBlockState());
      });
    }
  }

  private static boolean inventory(ChestBlockEntity chest, int slot, ItemStack stack) {
    for (int i = 0; i < chest.getContainerSize(); i++)
      if (!ItemStack.matches(chest.getItem(i), i == slot ? stack : ItemStack.EMPTY)) return false;
    return true;
  }

  private void checkChest(BlockPos target, BlockPos end) {
    c.check(c.readServer(p -> p.level().getBlockEntity(target) instanceof ChestBlockEntity left
        && p.level().getBlockEntity(end) instanceof ChestBlockEntity right
        && inventory(left, 0, new ItemStack(Items.EMERALD, 3))
        && inventory(right, 26, new ItemStack(Items.GOLD_INGOT, 5))),
        "Each half retains exactly its own inventory");
  }

  private void move(String name, BlockState first, BlockState second, Direction axis, boolean far) {
    c.label("Lift the " + name + " by the " + (far ? "second" : "first") + " half");
    // The pair spans the X chunk boundary on pickup and the Z boundary after turning.
    var source = new BlockPos(31, 80, 1);
    var target = source.offset(axis == Direction.UP ? 2 : 3, 0, -1);
    c.teleport(source.getX() + (axis == Direction.UP ? .5 : 1), 80, .4, 0, 0);
    var other = source.relative(axis);
    var turn = Rotation.COUNTERCLOCKWISE_90;
    var end = target.relative(turn.rotate(axis));
    c.server(p -> {
      var level = p.level();
      level.setBlock(source, first, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
      level.setBlock(other, second, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
      if (first.is(Blocks.CHEST)) {
        ((ChestBlockEntity) level.getBlockEntity(source)).setItem(0, new ItemStack(Items.EMERALD, 3));
        ((ChestBlockEntity) level.getBlockEntity(other)).setItem(26, new ItemStack(Items.GOLD_INGOT, 5));
      }
    });
    try {
      c.await("Both halves are visible", 50, () -> c.readClient(mc ->
          mc.level.getBlockState(source) == first && mc.level.getBlockState(other) == second));
      var hit = far ? other : source;
      c.aim(Vec3.atCenterOf(hit).add(0, axis == Direction.UP && !far ? .25 : 0, 0), 7);
      c.await("Crosshair over the requested half", 20, () -> c.readClient(mc ->
          mc.hitResult instanceof BlockHitResult result && result.getBlockPos().equals(hit)));
      CarriedBlock saved = null;
      try (var pixels = first.is(Blocks.CHEST) ? new CarryBlockPixels(CarryBlockPixels.Model.DOUBLE_CHEST) : null) {
        c.command(GunCommand.TOGGLE_GRAB);
        c.await("Both halves leave the grid", 40, () -> c.readServer(p ->
            p.level().getBlockState(source).isAir() && p.level().getBlockState(other).isAir()
                && p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
        int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
        c.look(0, 0, 7);
        c.await("The joint stays at the hold point on both sides", 50, () -> c.readServer(p ->
            CarryBlockChecks.steadyAt(p.level().getEntity(id), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())))
            && c.readClient(mc -> mc.level.getEntity(id) instanceof CarriedBlock block
                && block.getBoundingBox().getCenter().distanceTo(
                    CarryAnchor.holdPosition(mc.player.getEyePosition(), mc.player.getLookAngle())) < .05
                && (axis == Direction.UP ? block.getBoundingBox().getYsize() : block.getBoundingBox().getXsize()) > 1.9));
        if (far) {
          var frame = c.frame();
          c.save("held-" + name, frame);
          if (first.is(Blocks.CHEST)) CarryBlockPixels.checkChest(c, frame);
        }
        if (far && first.is(Blocks.CHEST)) {
          // Start in open space, then carry the narrower end up to the wall mid-turn.
          c.server(p -> Arena.fill(p.level(), 29, 80, -1, 29, 82, 3, Blocks.STONE));
          try {
            c.look(18, 0, 6);
            c.look(90, -10, 7);
            c.await("Both halves turn clockwise and reach the wall", 30, () -> c.readClient(mc ->
                mc.level.getEntity(id) instanceof CarriedBlock block
                    && block.state() == first.rotate(Rotation.CLOCKWISE_90)
                    && block.state(1) == second.rotate(Rotation.CLOCKWISE_90)
                    && block.getBoundingBox().getZsize() > 1.9 && block.getX() < 30.55 && pixels.turned()));
            pixels.verifyTurn(c);
          } finally {
            c.server(p -> Arena.fill(p.level(), 29, 80, -1, 29, 82, 3, Blocks.AIR));
          }
          c.look(0, 0, 18);
        }
        c.look(-90, 0, 15);
        c.await("Pair settles above the destination", 40, () -> c.readServer(p -> CarryBlockChecks.steadyAt(
            p.level().getEntity(id), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()))));
        if (far && first.is(Blocks.CHEST))
          saved = c.readServer(p -> (CarriedBlock) Spawns.reload(p.level().getEntity(id)));
        c.command(GunCommand.FIRE_ORANGE);
        c.aim(Vec3.atCenterOf(target), 7);
        c.await("Both halves land together after a quarter turn", 60, () -> c.readServer(p ->
            p.level().getEntity(id) == null && p.level().getBlockState(target) == first.rotate(turn)
                && p.level().getBlockState(end) == second.rotate(turn)) && c.readClient(mc ->
            mc.level.getEntity(id) == null && mc.level.getBlockState(target) == first.rotate(turn)
                && mc.level.getBlockState(end) == second.rotate(turn)));
        if (pixels != null) {
          String side = far ? "rightChest" : "leftChest";
          pixels.verify(c, side);
          pixels.verifySlide(c, side);
        }
      }
      if (first.is(Blocks.CHEST)) checkChest(target, end);
      if (saved != null) {
        c.label("Reload the rotated chest saved during the hold");
        var restored = saved;
        c.server(p -> {
          for (var pos : List.of(target, end)) {
            ((ChestBlockEntity) p.level().getBlockEntity(pos)).clearContent();
            p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
          }
          c.check(p.level().addFreshEntity(restored), "Reload the saved entity without a holder");
        });
        c.await("Reloaded chest lands in the saved orientation", 60, () -> c.readServer(p ->
            restored.isRemoved() && p.level().getBlockState(target) == first.rotate(turn)
                && p.level().getBlockState(end) == second.rotate(turn)));
        checkChest(target, end);
      }
    } finally {
      c.server(p -> {
        for (var pos : List.of(source, other, target, end)) {
          if (p.level().getBlockEntity(pos) instanceof ChestBlockEntity chest) chest.clearContent();
          p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
      });
    }
  }
}
