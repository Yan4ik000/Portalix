package dev.portalix.gametest.world;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.carry.EntityCarryWorld;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class BlockPassages {
  private static final BlockPos SOURCE = new BlockPos(24, 80, 2);
  private static final Vec3 SOUTH = new Vec3(0, 0, 1);
  private static final Vec3 UP = new Vec3(0, 1, 0);

  private enum Exit {
    FLOOR("Tilt the view across the vertical while holding a chest above a floor portal"),
    TURN("Return a double chest from a sideways floor portal"),
    CEILING("Carry a chest through a diagonal ceiling portal and back"),
    CHAIN("Pass a double chest through two portals one block apart"),
    VERTICAL("Pass a door through facing ceiling and floor portals one block apart");

    final String label;

    Exit(String label) {
      this.label = label;
    }
  }

  private final Arena arena;
  private final Course c;

  BlockPassages(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void run() {
    c.startTiming("block-passages");
    try {
      for (var exit : Exit.values()) roundTrip(exit);
    } finally {
      c.stopTiming();
    }
  }

  private void roundTrip(Exit exit) {
    c.label(exit.label);
    c.teleport(Arena.IN, 80, 1.5, 0, 0);
    boolean door = exit == Exit.VERTICAL;
    boolean chain = exit == Exit.CHAIN || door;
    boolean doubleChest = exit == Exit.TURN || exit == Exit.CHAIN;
    var second = UUID.randomUUID();
    var primary = door ? Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)
        : Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.FACING, doubleChest ? Direction.EAST : Direction.NORTH)
            .setValue(ChestBlock.TYPE, doubleChest ? ChestType.LEFT : ChestType.SINGLE);
    try {
      var first = c.readServer(p -> {
        var level = p.level();
        var dim = level.dimension();
        Arena.fill(level, 24, 80, 5, 24, 81, 5, Blocks.IRON_BLOCK);
        if (door) {
          Arena.fill(level, 28, 81, -6, 32, 81, -1, Blocks.IRON_BLOCK);
        } else if (chain) {
          Arena.fill(level, 30, 80, -5, 30, 81, -5, Blocks.IRON_BLOCK);
          Arena.fill(level, 30, 80, -3, 30, 81, -3, Blocks.IRON_BLOCK);
        }
        if (chain) Arena.fill(level, 36, 80, -1, 36, 81, -1, Blocks.IRON_BLOCK);
        if (exit == Exit.CEILING) Arena.fill(level, 29, 85, -8, 34, 85, -3, Blocks.IRON_BLOCK);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(SOURCE, primary, flags);
        if (door) level.setBlock(SOURCE.above(), primary.cycle(DoorBlock.HALF), flags);
        if (doubleChest) {
          level.setBlock(SOURCE.south(), primary.setValue(ChestBlock.TYPE, ChestType.RIGHT), flags);
          ((ChestBlockEntity) level.getBlockEntity(SOURCE.south())).setItem(26, new ItemStack(Items.EMERALD, 5));
        }
        var target = switch (exit) {
          case FLOOR -> new PortalEndpoint(dim, new Vec3(31.5, 80, -5.5), UP, SOUTH, 1, 2);
          case TURN -> new PortalEndpoint(dim, new Vec3(31.5, 80, -5.5), UP, new Vec3(1, 0, 0), 1, 2);
          case CEILING -> new PortalEndpoint(dim, new Vec3(31.5, 85, -5.5), UP.scale(-1), new Vec3(1, 0, 1), 1, 2);
          case CHAIN -> new PortalEndpoint(dim, Arena.BACK, SOUTH, UP, 1, 2);
          case VERTICAL -> new PortalEndpoint(dim, new Vec3(30.5, 81, -3.5), UP.scale(-1), SOUTH, 1, 2);
        };
        return Portals.pair(p, arena.gun, c.variant(),
            new PortalEndpoint(dim, Arena.FRONT, SOUTH.scale(-1), UP, 1, 2), target);
      });
      arena.awaitPair(first);
      var last = chain ? c.readServer(p -> Portals.pair(p, second, c.variant(),
          door ? new PortalEndpoint(p.level().dimension(), new Vec3(30.5, 80, -3.5), UP, SOUTH, 1, 2)
              : new PortalEndpoint(p.level().dimension(), Arena.BACK.add(SOUTH), SOUTH.scale(-1), UP, 1, 2),
          new PortalEndpoint(p.level().dimension(), new Vec3(36.5, 81, 0), SOUTH, UP, 1, 2))) : first;
      if (chain) arena.awaitPair(last);

      if (exit == Exit.FLOOR || exit == Exit.CHAIN) {
        drops(first.exit().endpoint().center(), chain ? last.exit().endpoint().center() : null);
        c.label(exit.label);
        c.teleport(Arena.IN, 80, 1.5, 0, 0);
      }
      c.aim(Vec3.atCenterOf(door ? SOURCE.above() : SOURCE), 8);
      c.command(GunCommand.TOGGLE_GRAB);
      c.await("Block lifted", 40, () -> c.readServer(p ->
          p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
      int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
      c.look(0, chain ? 17 : 10, 8);
      int passes = chain ? 2 : 1;
      try (var pixels = switch (exit) {
        case FLOOR -> new CarryBlockPixels();
        case VERTICAL -> new CarryBlockPixels(CarryBlockPixels.Model.DOOR);
        default -> null;
      }) {
        approach(passes);
        var destination = last.exit().endpoint().center();
        c.await("Block through the final opening on both sides", 60, () -> c.readServer(p ->
            p.level().getEntity(id) instanceof CarriedBlock block
                && EntityPortalState.of(block).crossingSequence() == passes
                && block.position().distanceTo(destination) < 2
                && (exit != Exit.TURN || block.getBoundingBox().getXsize() > 1.9))
            && c.readClient(mc -> mc.level.getEntity(id) instanceof CarriedBlock block
                && block.position().distanceTo(destination) < 2));
        if (exit == Exit.FLOOR) {
          var state = c.readServer(p -> ((CarriedBlock) p.level().getEntity(id)).state());
          for (float pitch : new float[]{.1f, -.1f, .1f}) {
            c.look(0, pitch, 4);
            c.await("Holder pitch reaches the server", 20, () -> c.readServer(p -> p.getXRot() * pitch > 0));
            c.check(c.readServer(p -> p.level().getEntity(id) instanceof CarriedBlock block
                && block.state() == state), "Crossing the vertical leaves the chest facing the same way");
          }
        }
        if (door) c.look(0, 10, 4);
        back(id, primary, passes * 2);
        if (pixels != null) pixels.verify(c, door ? "doorPassage" : "floorPassage");
      }
      if (exit == Exit.CHAIN) {
        c.check(c.readServer(p -> {
          var body = new EntityCarryWorld(p.level().getEntity(id));
          var face = last.entrance().endpoint().center();
          var hit = body.sweep(face.add(SOUTH.scale(3.5)), first.exit().endpoint().center(), null);
          double leadingEdge = hit.path().end().z - body.bounds().getZsize() / 2;
          return Math.abs(leadingEdge - (face.z + 1)) < 1e-6;
        }), "Approaching the second wall from behind stops at its solid back face");
        c.label("The second wall blocks the same chest when its portal closes");
        c.server(p -> Portals.registry().clear(second));
        c.await("Second pair closed", 40, () -> c.readClient(mc -> !PortalTopology.links(mc.level).contains(last)));
        approach(1);
        c.await("Leading edge stops against the solid wall", 40, () -> c.readServer(p ->
            p.level().getEntity(id) instanceof CarriedBlock block
                && EntityPortalState.of(block).crossingSequence() == 5
                && Math.abs(block.getBoundingBox().maxZ - last.entrance().endpoint().center().z) < .02));
        back(id, primary, 6);
      }
      c.command(GunCommand.FIRE_ORANGE);
      c.await("Block lands back on the holder's side", 60, () -> c.readServer(p -> {
        if (p.level().getEntity(id) != null) return false;
        for (var pos : BlockPos.betweenClosed(SOURCE.north(), SOURCE.south(2))) {
          if (p.level().getBlockState(pos) != primary) continue;
          if (door) return p.level().getBlockState(pos.above()) == primary.cycle(DoorBlock.HALF);
          return !doubleChest || p.level().getBlockEntity(pos.south()) instanceof ChestBlockEntity right
              && ItemStack.matches(right.getItem(26), new ItemStack(Items.EMERALD, 5));
        }
        return false;
      }));
    } finally {
      c.keys();
      c.server(p -> {
        if (chain) Portals.registry().clear(second);
        Portals.registry().clear(arena.gun);
        for (var pos : BlockPos.betweenClosed(SOURCE.north(), SOURCE.south(2)))
          if (p.level().getBlockEntity(pos) instanceof ChestBlockEntity part) part.clearContent();
        Arena.fill(p.level(), 24, 80, 1, 24, 81, 5, Blocks.AIR);
        if (door) Arena.fill(p.level(), 28, 81, -6, 32, 81, -1, Blocks.AIR);
        if (chain) Arena.fill(p.level(), 30, 80, -5, 36, 81, -1, Blocks.AIR);
        if (exit == Exit.CEILING) Arena.fill(p.level(), 29, 85, -8, 34, 85, -3, Blocks.AIR);
      });
    }
  }

  private void drops(Vec3 opening, @Nullable Vec3 farExit) {
    boolean chain = farExit != null;
    c.label(chain ? "Drop a double chest between the two openings" : "Drop a double chest across a floor opening");
    c.teleport(opening.x - 3.5, 80, opening.z, -90, 15);
    var left = SOURCE.east(4);
    var right = chain ? left.south() : left.east();
    var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, chain ? Direction.EAST : Direction.NORTH);
    var area = new AABB(BlockPos.containing(opening));
    if (chain) area = area.minmax(new AABB(BlockPos.containing(farExit)));
    var bounds = area.inflate(2);
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    try {
      int id = c.readServer(p -> {
        var level = p.level();
        level.setBlock(left, chest.setValue(ChestBlock.TYPE, ChestType.LEFT), flags);
        level.setBlock(right, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), flags);
        ((ChestBlockEntity) level.getBlockEntity(left)).setItem(0, new ItemStack(Items.DIAMOND, 3));
        ((ChestBlockEntity) level.getBlockEntity(right)).setItem(26, new ItemStack(Items.EMERALD, 5));
        var block = CarriedBlock.prepare(p, left);
        c.check(block != null && block.lift(p), "Lift both filled halves");
        // The joint is still inside the gap while the right half extends through the next portal.
        block.setPos(chain ? opening.add(0, -.5, .75) : opening.add(UP));
        return block.getId();
      });
      c.await("Recover both halves and their contents outside solid blocks", 40, () -> c.readServer(p -> {
        if (p.level().getEntity(id) != null) return false;
        int chests = 0, diamonds = 0, emeralds = 0, farChests = 0;
        for (var item : p.level().getEntitiesOfClass(ItemEntity.class, bounds)) {
          var stack = item.getItem();
          boolean far = chain && item.position().distanceTo(farExit) < 2;
          c.check(p.level().getBlockState(item.blockPosition()).isAir(), "Free space for " + stack);
          if (stack.is(Items.CHEST)) {
            chests += stack.getCount();
            if (far) farChests += stack.getCount();
          } else if (stack.is(Items.DIAMOND) && !far) diamonds += stack.getCount();
          else if (stack.is(Items.EMERALD) && far == chain) emeralds += stack.getCount();
        }
        c.check(chests == 2 && diamonds == 3 && emeralds == 5 && (!chain || farChests == 1),
            "Each half drops its own inventory at the corresponding opening");
        return true;
      }));
    } finally {
      c.server(p -> {
        for (var pos : new BlockPos[]{left, right}) {
          if (p.level().getBlockEntity(pos) instanceof ChestBlockEntity part) part.clearContent();
          p.level().setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
        }
        for (var entity : p.level().getEntities(p, bounds))
          if (entity instanceof ItemEntity || entity instanceof CarriedBlock) entity.discard();
      });
    }
  }

  private void approach(int openings) {
    c.keys("forward");
    c.await("Gun reaches through the final opening", 40, () -> c.readServer(p ->
        CarryAnchor.holdTarget(p).travel().size() == openings && p.getZ() >= (openings == 2 ? 3.98 : 3.55)));
    c.keys();
  }

  private void back(int id, BlockState state, int passes) {
    c.keys("back");
    c.await("Holder backs away from the wall", 40, () -> c.readServer(p -> p.getZ() <= 1.5));
    c.keys();
    c.await("Block returns with its original orientation", 50, () -> c.readServer(p ->
        p.level().getEntity(id) instanceof CarriedBlock block && block.state() == state
            && EntityPortalState.of(block).crossingSequence() == passes
            && CarryBlockChecks.steadyAt(block, CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())))
        && c.readClient(mc -> mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == state
            && CarryBindings.route(block).isEmpty()));
  }
}
