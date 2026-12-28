package dev.portalix.gametest.world;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryBlockRules;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gametest.movement.Portals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class CarryBlockChecks {
  private CarryBlockChecks() {}

  static boolean steadyAt(Entity block, Vec3 center) {
    // Release inherits the last carry step even though a held entity has zero delta movement.
    return block.getBoundingBox().getCenter().distanceTo(center) < .01
        && block.position().distanceToSqr(block.xo, block.yo, block.zo) < .01 * .01;
  }

  static void run(Arena arena) {
    var c = arena.c;
    c.label("Block carry rules");
    c.server(player -> {
      var level = ServerLevels.of(player);
      var pos = player.blockPosition().east();
      var stone = Blocks.STONE.defaultBlockState();
      c.check(CarryBlockRules.canPlace(level, pos, stone), "Solid ground supports a block");
      c.check(!CarryBlockRules.canPlace(level, pos.above(), stone), "Air cannot support a block");
      c.check(!CarryBlockRules.canPlace(level, player.blockPosition(), stone),
          "Cannot place inside a player");
      try {
        for (var block : List.of(Blocks.CRAFTING_TABLE, Blocks.ANVIL, Blocks.STONECUTTER,
            Blocks.GRINDSTONE, Blocks.ENCHANTING_TABLE, Blocks.SMITHING_TABLE)) {
          level.setBlockAndUpdate(pos, block.defaultBlockState());
          var menu = level.getBlockState(pos).getMenuProvider(level, pos);
          c.check(menu != null && player.openMenu(menu).isPresent(), "Open " + block);
          try {
            c.check(CarriedBlock.prepare(player, pos) == null, "Active workstation stays put " + block);
          } finally {
            player.closeContainer();
          }
          c.check(CarriedBlock.prepare(player, pos) != null, "Closed workstation can move " + block);
        }
        var movable = new ArrayList<>(List.of(Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.OAK_LEAVES, Blocks.GLASS,
            Blocks.SAND, Blocks.GRAVEL, Blocks.CHEST, Blocks.TRAPPED_CHEST,
            Blocks.CRAFTING_TABLE, Blocks.GRINDSTONE, Blocks.ANVIL, Blocks.LECTERN, Blocks.ENCHANTING_TABLE,
            Blocks.BREWING_STAND, Blocks.FURNACE, Blocks.SMOKER, Blocks.BLAST_FURNACE, Blocks.BARREL,
            Blocks.SHULKER_BOX, Blocks.DISPENSER, Blocks.DROPPER, Blocks.HOPPER, Blocks.CRAFTER,
            Blocks.CHISELED_BOOKSHELF, Blocks.NOTE_BLOCK, Blocks.JUKEBOX, Blocks.BEE_NEST, Blocks.BEEHIVE,
            Blocks.BELL, Blocks.CAULDRON, Blocks.COMPOSTER, Blocks.STONE_SLAB, Blocks.OAK_STAIRS,
            Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.MELON, Blocks.PUMPKIN));
        for (var block : BuiltInRegistries.BLOCK) {
          var id = BuiltInRegistries.BLOCK.getKey(block).toString();
          if (id.equals("minecraft:oak_shelf") || id.equals("minecraft:copper_chest")) movable.add(block);
        }
        for (var block : movable) {
          var state = block.defaultBlockState();
          level.setBlock(pos, state, Block.UPDATE_CLIENTS);
          c.check(CarriedBlock.prepare(player, pos) != null, "Can carry " + block);
          c.check(!CarryBlockRules.canPlace(level, pos, stone), "Cannot replace " + block);
        }
        var chest = Blocks.CHEST.defaultBlockState();
        for (var state : List.of(chest.setValue(ChestBlock.TYPE, ChestType.LEFT),
            chest.setValue(ChestBlock.WATERLOGGED, true),
            Blocks.BEDROCK.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState(),
            Blocks.DIAMOND_ORE.defaultBlockState(), Blocks.COAL_ORE.defaultBlockState(),
            Blocks.NETHER_QUARTZ_ORE.defaultBlockState(), Blocks.SPAWNER.defaultBlockState(),
            Blocks.OBSERVER.defaultBlockState(), Blocks.TRIAL_SPAWNER.defaultBlockState(),
            Blocks.VAULT.defaultBlockState(), Blocks.REINFORCED_DEEPSLATE.defaultBlockState(),
            Blocks.OAK_DOOR.defaultBlockState(),
            Blocks.PISTON_HEAD.defaultBlockState(), Blocks.OAK_SIGN.defaultBlockState(),
            Blocks.STONE_PRESSURE_PLATE.defaultBlockState(), Blocks.STONE_BUTTON.defaultBlockState(),
            Blocks.TORCH.defaultBlockState(), Blocks.LEVER.defaultBlockState(), Blocks.REPEATER.defaultBlockState(),
            Blocks.WATER.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
            Blocks.POWDER_SNOW.defaultBlockState(),
            Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2))) {
          level.setBlock(pos, state, Block.UPDATE_CLIENTS);
          c.check(level.getBlockState(pos) == state && !CarryBlockRules.canGrab(player, level, pos, state),
              "Cannot carry " + state);
          c.check(!CarryBlockRules.canPlace(level, pos, stone), "Cannot replace " + state);
        }
        for (var block : List.of(Blocks.SHORT_GRASS, Blocks.SNOW)) {
          var state = block.defaultBlockState();
          level.setBlock(pos, state, Block.UPDATE_CLIENTS);
          c.check(level.getBlockState(pos) == state && !CarryBlockRules.canGrab(player, level, pos, state)
              && CarryBlockRules.canPlace(level, pos, stone), "Can land on but not carry " + block);
        }
      } finally {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
      }
    });
    portalSupport(arena);
    lowPassage(arena);
    placementEffects(arena);
  }

  private static void lowPassage(Arena arena) {
    var c = arena.c;
    c.label("Slide a low block over carpet beneath a ceiling");
    c.server(player -> {
      var level = ServerLevels.of(player);
      var source = player.blockPosition().east(2);
      var opening = source.east();
      var stone = Blocks.STONE.defaultBlockState();
      try {
        level.setBlockAndUpdate(opening, Blocks.MOSS_CARPET.defaultBlockState());
        level.setBlockAndUpdate(opening.above(), stone);
        for (var type : List.of(Blocks.CHEST, Blocks.STONE_SLAB, Blocks.STONE)) {
          level.setBlockAndUpdate(source, type.defaultBlockState());
          var block = CarriedBlock.prepare(player, source);
          c.check(block != null && block.lift(player), "Lift " + type);
          try {
            c.check(!level.isUnobstructed(stone, source, CollisionContext.empty()),
                "A carried block prevents building in its place");
            block.setPos(block.position().add(0, 1.0 / 16, 0));
            c.check(level.noCollision(block, block.getBoundingBox().expandTowards(1, 0, 0)) == (type != Blocks.STONE),
                "Carpet leaves room for a chest or slab, but not a full cube");
          } finally {
            block.discard();
          }
        }
      } finally {
        level.removeBlock(source, false);
        level.removeBlock(opening, false);
        level.removeBlock(opening.above(), false);
      }
    });
  }

  private static void placementEffects(Arena arena) {
    var c = arena.c;
    c.label("Land a powered door, dropper, cauldron, golem head, bell and concrete powder");
    var source = new BlockPos(24, 80, 3);
    var door = new BlockPos(20, 80, 6);
    var dropper = door.east(2);
    var cauldron = dropper.east(2);
    var comparator = cauldron.east(2);
    var snow = comparator.east(2);
    var bell = snow.east(4);
    var powder = bell.east(3);
    var area = new AABB(door).minmax(new AABB(powder.above(3))).inflate(3);
    try {
      // Stand inside the closed panel's volume but clear of the powered door.
      c.teleport(door.getX() + .65, door.getY(), door.getZ() + .85, 0, 0);
      c.server(p -> {
        var level = p.level();
        level.setBlockAndUpdate(door.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(dropper.north(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(cauldron.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(comparator, Blocks.COMPARATOR.defaultBlockState()
            .setValue(ComparatorBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(snow, Blocks.SNOW_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(snow.above(), Blocks.SNOW_BLOCK.defaultBlockState());

        var lower = Blocks.IRON_DOOR.defaultBlockState();
        level.setBlock(source, lower, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(source.above(), lower.cycle(DoorBlock.HALF), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        releaseAbove(p, source, door);
        level.setBlockAndUpdate(source, Blocks.DROPPER.defaultBlockState()
            .setValue(DispenserBlock.FACING, Direction.NORTH));
        ((Container) level.getBlockEntity(source)).setItem(0, new ItemStack(Items.DIAMOND, 2));
        releaseAbove(p, source, dropper);
        level.setBlockAndUpdate(source, Blocks.WATER_CAULDRON.defaultBlockState()
            .setValue(LayeredCauldronBlock.LEVEL, 3));
        releaseAbove(p, source, cauldron);
        level.setBlockAndUpdate(source, Blocks.CARVED_PUMPKIN.defaultBlockState());
        releaseAbove(p, source, snow.above(2));

        for (var wall : List.of(source.west(), source.east(), bell.west()))
          level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BELL.defaultBlockState()
            .setValue(BellBlock.ATTACHMENT, BellAttachType.DOUBLE_WALL).setValue(BellBlock.FACING, Direction.EAST));
        releaseAbove(p, source, bell);

        var water = powder.east();
        for (var wall : List.of(water.north(), water.south(), water.east()))
          level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        level.setBlock(water, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        var dry = BuiltInRegistries.BLOCK.stream()
            .filter(b -> "minecraft:white_concrete_powder".equals(BuiltInRegistries.BLOCK.getKey(b).toString()))
            .findFirst().orElseThrow();
        level.setBlockAndUpdate(source, dry.defaultBlockState());
        releaseAbove(p, source, powder);
      });
      c.await("Blocks finish landing", 40, () -> c.readServer(p ->
          p.level().getEntitiesOfClass(CarriedBlock.class, area).isEmpty()));
      c.await("Dropper fires into the barrel and comparator reads through stone", 20, () -> c.readServer(p ->
          p.level().getBlockEntity(dropper.north()) instanceof Container barrel
              && barrel.countItem(Items.DIAMOND) == 1
              && p.level().getBlockEntity(comparator) instanceof ComparatorBlockEntity meter
              && meter.getOutputSignal() == 3));
      c.server(p -> {
        var level = p.level();
        for (var pos : List.of(door, door.above())) {
          var state = level.getBlockState(pos);
          c.check(state.is(Blocks.IRON_DOOR) && state.getValue(DoorBlock.POWERED) && state.getValue(DoorBlock.OPEN),
              "Both halves open on powered ground");
        }
        c.check(level.getBlockEntity(dropper) instanceof Container inventory
            && inventory.countItem(Items.DIAMOND) == 1,
            "The powered dropper sent exactly one item");
        var mounted = level.getBlockState(bell);
        c.check(mounted.is(Blocks.BELL) && mounted.getValue(BellBlock.ATTACHMENT) == BellAttachType.SINGLE_WALL
            && mounted.getValue(BellBlock.FACING) == Direction.WEST, "Bell uses the only remaining wall");
        c.check("minecraft:white_concrete".equals(BuiltInRegistries.BLOCK.getKey(
            level.getBlockState(powder).getBlock()).toString()), "Powder hardens beside water");
        c.check(level.getEntities(p, area).stream().filter(CarryBlockChecks::snowGolem).count() == 1
            && level.getEntitiesOfClass(ItemEntity.class, area).stream()
                .noneMatch(i -> i.getItem().is(Items.CARVED_PUMPKIN))
            && p.getInventory().countItem(Items.CARVED_PUMPKIN) == 0, "One golem consumes one pumpkin");
      });
    } finally {
      c.server(p -> {
        var level = p.level();
        Arena.fill(level, 19, 80, 3, 37, 84, 7, Blocks.AIR);
        for (var entity : level.getEntities(p, area)) {
          if (entity instanceof ItemEntity || entity instanceof CarriedBlock || snowGolem(entity)) entity.discard();
        }
      });
      c.teleport(Arena.IN, 80, .5, 0, 0);
    }
  }

  private static boolean snowGolem(Entity entity) {
    return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals("minecraft:snow_golem");
  }

  private static void releaseAbove(ServerPlayer player, BlockPos source, BlockPos target) {
    var block = CarriedBlock.prepare(player, source);
    if (block == null || !block.lift(player))
      throw new AssertionError("Cannot lift " + player.level().getBlockState(source));
    block.setPos(block.feet(target).add(0, 1, 0));
  }

  private static void portalSupport(Arena arena) {
    var c = arena.c;
    c.server(player -> {
      var level = ServerLevels.of(player);
      var support = new BlockPos(24, 80, 5);
      var stone = Blocks.STONE.defaultBlockState();
      var entrance = new PortalEndpoint(level.dimension(), Arena.FRONT, new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
      var registry = Portals.registry();
      try {
        level.setBlockAndUpdate(support, stone);
        level.setBlockAndUpdate(support.above(), stone);
        c.check(CarryBlockRules.canGrab(player, level, support, stone)
            && CarryBlockRules.canPlace(level, support.north(), stone), "Stone is movable before portal placement");
        c.check(registry.apply(player, arena.gun, PortalColor.BLUE, entrance, c.variant(), player::isAlive),
            "Single portal placed on stone");
        c.check(!CarryBlockRules.canGrab(player, level, support, stone)
            && !CarryBlockRules.canGrab(player, level, support.above(), stone)
            && !CarryBlockRules.canPlace(level, support.north(), stone),
            "An unlinked portal protects both backing blocks and the opening");
      } finally {
        registry.clear(arena.gun);
        level.removeBlock(support.above(), false);
        level.removeBlock(support, false);
      }
    });
  }
}
