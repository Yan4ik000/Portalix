package dev.portalix.gametest.world;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gametest.Course;
import dev.portalix.network.gun.GunCommand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ContainerCarry {
  private static final BlockPos SOURCE = new BlockPos(20, 80, -4);
  private static final BlockPos TARGET = new BlockPos(22, 80, -6);
  private static final AABB AREA = new AABB(SOURCE).minmax(new AABB(TARGET)).inflate(2);
  private final Course c;

  ContainerCarry(Arena arena) {
    c = arena.c;
  }

  void run() {
    // A nearly centered drop must still finish the slide, even for sub-pixel steps.
    c.teleport(TARGET.getX() + .5 - CarryAnchor.DISTANCE + .002, 80, -5.5, 0, 0);
    var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST);
    try {
      pendingDispense();
      jukebox();
      blankBook();
      furnace();
      packedDrop(Blocks.SHULKER_BOX.defaultBlockState());
      packedDrop(Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 4));
      c.label("Move a loaded chest");
      c.server(p -> {
        p.level().setBlockAndUpdate(SOURCE, state);
        var chest = (ChestBlockEntity) p.level().getBlockEntity(SOURCE);
        chest.setItem(25, cargo());
      });
      c.await("Chest reaches the client", 60, () -> c.readClient(mc ->
          mc.level.getBlockEntity(SOURCE) instanceof ChestBlockEntity));
      c.aim(Vec3.atCenterOf(SOURCE), 7);
      try (var pixels = new CarryBlockPixels()) {
        move(state);
        c.photo("placed-chest");
        pixels.verify(c, "chest");
        pixels.verifySlide(c, "chest");
      }
      landOnSlab();
    } finally {
      clear();
    }
  }

  private void pendingDispense() {
    c.label("Move a triggered dropper before it fires and reuse its old cell");
    try {
      c.server(p -> {
        var level = ServerLevels.of(p);
        var dropper = Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.NORTH);
        for (var pos : List.of(SOURCE, TARGET))
          level.setBlockAndUpdate(pos.north(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(TARGET.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(SOURCE, dropper);
        ((Container) level.getBlockEntity(SOURCE)).setItem(0, new ItemStack(Items.DIAMOND, 2));
        level.setBlockAndUpdate(SOURCE.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        c.check(level.getBlockTicks().hasScheduledTick(SOURCE, Blocks.DROPPER), "A dispense is pending");
        releaseAboveTarget(p);
        level.removeBlock(SOURCE.east(), false);
        level.setBlockAndUpdate(SOURCE, dropper);
        ((Container) level.getBlockEntity(SOURCE)).setItem(0, new ItemStack(Items.EMERALD, 2));
      });
      c.await("The moved dropper fires exactly once", 40, () -> c.readServer(p ->
          p.level().getBlockEntity(TARGET) instanceof Container moved && moved.countItem(Items.DIAMOND) == 1
              && p.level().getBlockEntity(TARGET.north()) instanceof Container barrel
              && barrel.countItem(Items.DIAMOND) == 1));
      c.check(c.readServer(p -> p.level().getBlockEntity(SOURCE) instanceof Container replacement
          && replacement.countItem(Items.EMERALD) == 2
          && p.level().getBlockEntity(SOURCE.north()) instanceof Container barrel && barrel.isEmpty()),
          "The replacement did not inherit the original pulse");
    } finally {
      c.server(p -> {
        for (var pos : List.of(SOURCE, TARGET)) {
          if (p.level().getBlockEntity(pos.north()) instanceof Container barrel) barrel.clearContent();
          p.level().removeBlock(pos.north(), false);
          p.level().removeBlock(pos.east(), false);
        }
      });
      clear();
    }
  }

  private void jukebox() {
    c.label("Keep the elapsed time of a playing disc");
    long before = c.readServer(p -> {
      var level = ServerLevels.of(p);
      level.setBlockAndUpdate(SOURCE, Blocks.JUKEBOX.defaultBlockState());
      var jukebox = (JukeboxBlockEntity) level.getBlockEntity(SOURCE);
      jukebox.setTheItem(new ItemStack(Items.MUSIC_DISC_13));
      var song = jukebox.getSongPlayer();
      for (int i = 0; i < 200; i++) song.tick(level, level.getBlockState(SOURCE));
      long elapsed = song.getTicksSinceSongStarted();
      releaseAboveTarget(p);
      return elapsed;
    });
    c.await("The jukebox lands with the same disc", 40, () -> c.readServer(p ->
        p.level().getBlockEntity(TARGET) instanceof JukeboxBlockEntity box && box.getTheItem().is(Items.MUSIC_DISC_13)));
    c.check(before > 0 && c.readServer(p -> {
      var song = ((JukeboxBlockEntity) p.level().getBlockEntity(TARGET)).getSongPlayer();
      return song.isPlaying() && song.getTicksSinceSongStarted() >= before;
    }), "The disc was not restarted");
    clear();
  }

  private void blankBook() {
    c.label("Move a lectern with an unwritten book");
    c.server(p -> {
      var level = p.level();
      level.setBlockAndUpdate(SOURCE, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true));
      ((LecternBlockEntity) level.getBlockEntity(SOURCE)).setBook(new ItemStack(Items.WRITABLE_BOOK));
      releaseAboveTarget(p);
    });
    c.await("The blank book is still on the lectern", 40, () -> c.readServer(p ->
        p.level().getBlockEntity(TARGET) instanceof LecternBlockEntity lectern
            && ItemStack.matches(lectern.getBook(), new ItemStack(Items.WRITABLE_BOOK))));
    clear();
  }

  private void releaseAboveTarget(ServerPlayer player) {
    var state = player.level().getBlockState(SOURCE);
    var block = CarriedBlock.prepare(player, SOURCE);
    c.check(block != null && block.lift(player), "Lift " + state);
    block.setPos(block.feet(TARGET).add(0, 1, 0));
  }

  private void furnace() {
    c.label("Move a burning furnace");
    int initialExperience = c.readServer(p -> p.totalExperience);
    c.server(p -> {
      var level = ServerLevels.of(p);
      level.setBlockAndUpdate(SOURCE, Blocks.FURNACE.defaultBlockState());
      var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(SOURCE);
      furnace.setItem(0, new ItemStack(Items.RAW_GOLD, 3));
      furnace.setItem(1, new ItemStack(Items.COAL));
      // Start with one completed recipe worth exactly one XP and a second one in progress.
      for (int i = 0; i < 400 && furnace.getItem(2).isEmpty(); i++)
        AbstractFurnaceBlockEntity.serverTick(level, SOURCE, level.getBlockState(SOURCE), furnace);
      c.check(furnace.countItem(Items.GOLD_INGOT) == 1, "The first gold ingot is ready");
    });
    c.aim(Vec3.atCenterOf(SOURCE), 7);
    c.await("Smelting is underway", 60, () -> c.readServer(p -> progress(p, SOURCE) > .1));
    float before = c.readServer(p -> progress(p, SOURCE));
    float fuel = c.readServer(p -> menu(p, SOURCE).getLitProgress());
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("Furnace leaves the grid", 40, () -> c.readServer(p -> p.level().getBlockState(SOURCE).isAir()));
    c.look(-90, 0, 18);
    aboveTarget();
    c.command(GunCommand.FIRE_ORANGE);
    c.aim(Vec3.atCenterOf(TARGET), 8);
    c.await("Furnace lands", 60, () -> c.readServer(p ->
        p.level().getBlockEntity(TARGET) instanceof AbstractFurnaceBlockEntity));
    c.server(p -> {
      var furnace = (AbstractFurnaceBlockEntity) p.level().getBlockEntity(TARGET);
      c.check(progress(p, TARGET) >= before && furnace.countItem(Items.RAW_GOLD) == 2
          && furnace.countItem(Items.GOLD_INGOT) == 1 && experience(p) == initialExperience
          && furnace.countItem(Items.COAL) == 0 && menu(p, TARGET).getLitProgress() <= fuel,
          "The last fuel item burns without resetting the gauge or the smelting progress");
    });
    float after = c.readServer(p -> progress(p, TARGET));
    c.await("The placed furnace keeps smelting", 20, () -> c.readServer(p -> progress(p, TARGET) > after));
    checkDrops();
    c.label("Recover furnace contents and XP with block drops off");
    boolean previous = c.readServer(p -> BlockDropRule.set(ServerLevels.of(p), false));
    try {
      dropOnSlab();
      c.server(p -> {
        var drops = drops(p);
        c.check(drops.stream().noneMatch(s -> s.is(Items.FURNACE))
            && drops.stream().filter(s -> s.is(Items.GOLD_INGOT)).mapToInt(ItemStack::getCount).sum() == 1
            && drops.stream().filter(s -> s.is(Items.RAW_GOLD)).mapToInt(ItemStack::getCount).sum() == 2,
            "Block drops off suppresses the furnace but keeps both slots intact");
        c.check(experience(p) == initialExperience + 1, "Smelting XP drops once with the contents");
      });
    } finally {
      c.server(p -> {
        BlockDropRule.set(ServerLevels.of(p), previous);
        if (p.totalExperience > initialExperience) p.giveExperiencePoints(initialExperience - p.totalExperience);
      });
    }
    clear();
  }

  private static int experience(ServerPlayer player) {
    return player.totalExperience + player.level().getEntitiesOfClass(ExperienceOrb.class, AREA).stream()
        .mapToInt(ExperienceOrb::getValue).sum();
  }

  private static AbstractFurnaceMenu menu(ServerPlayer player, BlockPos pos) {
    var furnace = (AbstractFurnaceBlockEntity) player.level().getBlockEntity(pos);
    return (AbstractFurnaceMenu) furnace.createMenu(0, player.getInventory(), player);
  }

  private static float progress(ServerPlayer player, BlockPos pos) {
    var menu = menu(player, pos);
    return menu.isLit() ? menu.getBurnProgress() : 0;
  }

  private void move(BlockState state) {
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("The gun holds the chest", 40, () -> c.readServer(p ->
        p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
    int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
    c.check(c.readServer(p -> p.level().getBlockState(SOURCE).isAir()
        && p.level().getBlockEntity(SOURCE) == null && !p.level().getEntity(id).isPickable()),
        "Neither the old block nor the moving chest can be opened");
    c.await("Client sees a carried chest with no remaining block entity", 60, () -> c.readClient(mc ->
        CarryBindings.heldEntityId(mc.level, mc.player.getId()) == id
            && mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == state
            && mc.level.getBlockState(SOURCE).isAir() && mc.level.getBlockEntity(SOURCE) == null));
    checkDrops();

    c.look(-90, 0, 18);
    aboveTarget();
    c.command(GunCommand.RELEASE);
    c.await("Released the loaded chest", 10, () -> c.readServer(p ->
        CarryBindings.heldEntityId(p.level(), p.getId()) < 0));
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("Catch the same chest before it lands", 10, () -> c.readServer(p ->
        CarryBindings.heldEntityId(p.level(), p.getId()) == id));
    aboveTarget();
    c.command(GunCommand.FIRE_ORANGE);
    c.aim(Vec3.atCenterOf(TARGET), 8);
    var rotated = state.rotate(Rotation.COUNTERCLOCKWISE_90);
    c.await("Chest settles in the nearest cell with its new facing", 60, () ->
        c.readServer(p -> p.level().getEntity(id) == null && p.level().getBlockState(TARGET) == rotated)
            && c.readClient(mc -> mc.level.getEntity(id) == null && mc.level.getBlockState(TARGET) == rotated));
    c.check(c.readServer(p -> p.level().getBlockState(SOURCE).isAir()
        && p.level().getBlockEntity(TARGET) instanceof ChestBlockEntity chest
        && ItemStack.matches(chest.getItem(25), cargo()) && chest.countItem(Items.DIAMOND) == 7),
        "The same seven named diamonds occupy one slot in the moved chest");
    checkDrops();
  }

  private void aboveTarget() {
    c.await("Container steady above the target cell", 30, () -> c.readServer(p -> {
      var block = p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId()));
      return block instanceof CarriedBlock && CarryBlockChecks.steadyAt(block,
          p.getEyePosition().add(CarryAnchor.DISTANCE, 0, 0));
    }));
  }

  private void landOnSlab() {
    c.label("Drop a chest without a full supporting surface");
    dropOnSlab();
    c.server(p -> {
      var drops = drops(p);
      var diamonds = cargo();
      c.check(p.level().getBlockState(TARGET).is(Blocks.STONE_SLAB)
          && drops.stream().filter(s -> s.is(Items.CHEST)).mapToInt(ItemStack::getCount).sum() == 1
          && drops.stream().filter(s -> ItemStack.isSameItemSameComponents(s, diamonds))
              .mapToInt(ItemStack::getCount).sum() == diamonds.getCount(),
          "Chest and contents drop once without replacing the slab");
    });
  }

  private void packedDrop(BlockState state) {
    c.label(state.is(Blocks.BEEHIVE) ? "Drop an inhabited hive" : "Drop a filled shulker box");
    c.server(p -> {
      p.level().setBlockAndUpdate(TARGET, state);
      var entity = p.level().getBlockEntity(TARGET);
      if (entity instanceof BeehiveBlockEntity hive) hive.storeBee(BeehiveBlockEntity.Occupant.create(0));
      else ((Container) entity).setItem(12, cargo());
    });
    c.aim(Vec3.atCenterOf(TARGET), 7);
    c.await("Container is visible before pickup", 40, () -> c.readClient(mc ->
        mc.level.getBlockState(TARGET) == state));
    dropOnSlab();
    c.server(p -> {
      var drops = drops(p);
      var packed = drops.stream().filter(s -> s.is(state.getBlock().asItem())).toList();
      c.check(packed.size() == 1 && packed.getFirst().getCount() == 1
          && drops.stream().noneMatch(s -> s.is(Items.DIAMOND)), "Only one packed container drops");
      var stack = packed.getFirst();
      var restored = ((EntityBlock) state.getBlock()).newBlockEntity(TARGET, state);
      restored.applyComponentsFromItemStack(stack);
      if (restored instanceof BeehiveBlockEntity hive) {
        c.check(hive.getOccupantCount() == 1 && stack.get(DataComponents.BLOCK_STATE).get(BeehiveBlock.HONEY_LEVEL) == 4,
            "The hive item retains its bee and honey");
      } else {
        c.check(ItemStack.matches(((Container) restored).getItem(12), cargo()), "Shulker cargo stays in its slot");
      }
    });
    clear();
  }

  private void dropOnSlab() {
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("Placed container can be picked up", 40, () -> c.readServer(p ->
        p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
    c.look(-90, 0, 7);
    aboveTarget();
    c.server(p -> p.level().setBlockAndUpdate(TARGET, Blocks.STONE_SLAB.defaultBlockState()));
    c.command(GunCommand.FIRE_ORANGE);
    c.aim(Vec3.atCenterOf(TARGET), 8);
    c.await("Container finishes falling onto the slab", 50, () -> c.readServer(p ->
        p.level().getEntitiesOfClass(CarriedBlock.class, AREA).isEmpty()));
  }

  private static ArrayList<ItemStack> drops(ServerPlayer player) {
    // Items can bounce off the slab and reach the player during the camera turn.
    var drops = new ArrayList<ItemStack>();
    for (var item : player.level().getEntitiesOfClass(ItemEntity.class, AREA)) drops.add(item.getItem());
    var inventory = player.getInventory();
    for (int i = 0; i < inventory.getContainerSize(); i++) drops.add(inventory.getItem(i));
    return drops;
  }

  private void clear() {
    c.server(p -> {
      for (var block : p.level().getEntitiesOfClass(CarriedBlock.class, AREA)) block.discard();
      for (var pos : List.of(SOURCE, TARGET)) {
        if (p.level().getBlockEntity(pos) instanceof Container container) container.clearContent();
        p.level().removeBlock(pos, false);
      }
      for (var item : p.level().getEntitiesOfClass(ItemEntity.class, AREA)) item.discard();
      for (var orb : p.level().getEntitiesOfClass(ExperienceOrb.class, AREA)) orb.discard();
      var inventory = p.getInventory();
      for (int i = 0; i < inventory.getContainerSize(); i++) {
        var stack = inventory.getItem(i);
        if (stack.is(Items.CHEST) || stack.is(Items.BEEHIVE) || stack.is(Items.SHULKER_BOX)
            || stack.is(Items.RAW_GOLD) || stack.is(Items.GOLD_INGOT) || stack.is(Items.FURNACE)
            || ItemStack.isSameItemSameComponents(stack, cargo()))
          inventory.setItem(i, ItemStack.EMPTY);
      }
    });
  }

  private static ItemStack cargo() {
    var stack = new ItemStack(Items.DIAMOND, 7);
    stack.set(DataComponents.CUSTOM_NAME, Component.literal("Cargo"));
    return stack;
  }

  private void checkDrops() {
    c.check(c.readServer(p -> p.level().getEntitiesOfClass(ItemEntity.class, AREA).isEmpty()
        && p.getInventory().countItem(Items.DIAMOND) == 0), "No container or contents dropped or picked up");
  }
}
