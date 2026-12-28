package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import dev.portalix.gametest.world.mixin.ActionAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class InteractionScene {
  private static final BlockPos TARGET = new BlockPos(30, 80, -3);
  private final Arena arena;
  private final Course c;

  InteractionScene(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void run() {
    arena.pillars();
    arena.pair();
    c.server(p -> {
      Arena.fill(p.level(), 16, 79, -11, 26, 79, 11, Blocks.OAK_PLANKS);
      Arena.fill(p.level(), 27, 79, -11, 27, 79, 11, Blocks.AIR);
      Arena.fill(p.level(), 28, 79, -11, 38, 79, 11, Blocks.DEEPSLATE_TILES);
    });
    c.teleport(Arena.IN, 80, 3.65, 0, 0);
    c.check(c.readServer(p -> p.getEyePosition().distanceTo(Vec3.atCenterOf(TARGET)) > 8),
        "Remote target is outside ordinary interaction range");
    chest();
    blocks();
    attack();
    pickup();
  }

  private void chest() {
    c.label("Open a chest through a portal");
    c.server(p -> {
      p.level().setBlockAndUpdate(TARGET, Blocks.CHEST.defaultBlockState());
      var chest = (ChestBlockEntity) p.level().getBlockEntity(TARGET);
      chest.setItem(13, new ItemStack(Items.DIAMOND, 7));
    });
    state(TARGET, Blocks.CHEST);
    c.startTiming("chest");
    aim(TARGET, 80.5);
    use();
    c.await("Server and client open the remote chest with its contents", 40, () ->
        c.readServer(p -> p.containerMenu instanceof ChestMenu)
            && c.readClient(mc -> mc.player.containerMenu instanceof ChestMenu menu
                && menu.getSlot(13).getItem().is(Items.DIAMOND)
                && menu.getSlot(13).getItem().getCount() == 7));
    c.ticks(14);
    c.check(c.readClient(mc -> mc.player.containerMenu instanceof ChestMenu), "Chest stays open");
    c.client(mc -> mc.player.closeContainer());
    c.await("Remote chest closed", 40, () -> c.readServer(p -> p.containerMenu == p.inventoryMenu));
    c.stopTiming();
  }

  private void blocks() {
    c.label("Mine, place and flatten");
    c.server(p -> {
      ((ChestBlockEntity) p.level().getBlockEntity(TARGET)).clearContent();
      p.level().setBlockAndUpdate(TARGET, Blocks.IRON_BLOCK.defaultBlockState());
    });
    state(TARGET, Blocks.IRON_BLOCK);
    c.startTiming("blocks");
    aim(TARGET, 80.5);
    attackClick();
    state(TARGET, Blocks.AIR);
    c.ticks(6);
    arena.hand(new ItemStack(Items.GOLD_BLOCK));
    aim(TARGET.below(), 80);
    use();
    state(TARGET, Blocks.GOLD_BLOCK);
    c.ticks(8);
    aim(TARGET, 80.5);
    attackClick();
    state(TARGET, Blocks.AIR);
    arena.hand(new ItemStack(Items.WATER_BUCKET));
    aim(TARGET.below(), 80);
    use();
    state(TARGET, Blocks.WATER);
    c.ticks(6);
    arena.hand(new ItemStack(Items.BUCKET));
    aim(TARGET.below(), 80);
    use();
    state(TARGET, Blocks.AIR);
    c.await("Empty bucket scooped remote water", 40, () ->
        c.readServer(p -> p.getInventory().countItem(Items.WATER_BUCKET) > 0));
    // Grass can decay under the opaque blocks. Install the shovel target only once exposed.
    c.server(p -> p.level().setBlockAndUpdate(TARGET.below(), Blocks.GRASS_BLOCK.defaultBlockState()));
    state(TARGET.below(), Blocks.GRASS_BLOCK);
    arena.hand(new ItemStack(Items.IRON_SHOVEL));
    aim(TARGET.below(), 80);
    use();
    state(TARGET.below(), Blocks.DIRT_PATH);
    c.ticks(10);
    c.stopTiming();
  }

  private void attack() {
    c.label("Remote melee and knockback");
    arena.hand(ItemStack.EMPTY);
    c.server(p -> {
      p.level().setBlockAndUpdate(TARGET.below(), Blocks.DEEPSLATE_TILES.defaultBlockState());
      Arena.fill(p.level(), 29, 83, -4, 31, 83, -1, Blocks.STONE);
    });
    var at = new Vec3(Arena.OUT, 80, -2.5);
    int id = arena.spawn("zombie", at, mob -> mob.setYRot(180));
    c.startTiming("melee");
    c.aim(virtual(at.add(0, 1.1, 0)), 8);
    c.await("Zombie picked through portal", 40, () -> c.readClient(mc ->
        mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == id));
    float health = c.readServer(p -> {
      var zombie = (Mob) p.level().getEntity(id);
      // Keep normal physics for knockback without letting the zombie walk away.
      zombie.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
      zombie.setNoAi(false);
      return zombie.getHealth();
    });
    attackClick();
    c.await("Remote zombie takes damage and recoils away from the exit", 25, () ->
        c.readServer(p -> p.level().getEntity(id) instanceof LivingEntity zombie
            && zombie.getHealth() < health && zombie.getZ() > at.z + .12));
    c.await("Knockback replicated", 25, () ->
        c.readClient(mc -> mc.level.getEntity(id).getZ() > at.z + .12));
    c.ticks(10);
    c.stopTiming();
    arena.discard(id);
  }

  private void pickup() {
    c.label("Pick up items on both sides of the portal");
    c.teleport(Arena.IN, 80, 4.35, 0, 20);
    int local = drop(Arena.FRONT.add(.18, .15, -.25));
    int remote = drop(Arena.BACK.add(-.18, .15, .4));
    int before = c.readServer(p -> p.getInventory().countItem(Items.EMERALD));
    c.startTiming("pickup");
    c.ticks(10);
    c.server(p -> {
      ((ItemEntity) p.level().getEntity(local)).setNoPickUpDelay();
      ((ItemEntity) p.level().getEntity(remote)).setNoPickUpDelay();
    });
    c.await("Both pickups reach the inventory exactly once", 40, () ->
        c.readServer(p -> p.getInventory().countItem(Items.EMERALD) == before + 2)
            && c.readClient(mc -> mc.player.getInventory().countItem(Items.EMERALD) == before + 2
                && mc.level.getEntity(local) == null && mc.level.getEntity(remote) == null));
    c.ticks(10);
    c.stopTiming();
  }

  private int drop(Vec3 position) {
    return arena.spawn("item", position, entity -> {
      var item = (ItemEntity) entity;
      item.setItem(new ItemStack(Items.EMERALD));
      item.setDeltaMovement(Vec3.ZERO);
      item.setNoGravity(true);
      item.setNeverPickUp();
    });
  }

  private void state(BlockPos pos, Block block) {
    c.await("Block at " + pos + " becomes " + block, 40, () ->
        c.readServer(p -> p.level().getBlockState(pos).is(block))
            && c.readClient(mc -> mc.level.getBlockState(pos).is(block)));
  }

  // These parallel portals preserve world axes. Aim at the virtual image and let Minecraft pick.
  private static Vec3 virtual(Vec3 remote) {
    return remote.subtract(Arena.BACK).add(Arena.FRONT);
  }

  private void aim(BlockPos target, double y) {
    c.aim(virtual(new Vec3(target.getX() + .5, y, target.getZ() + .5)), 6);
    c.await("Remote block picked at " + target, 40, () -> c.readClient(mc ->
        mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && hit.getBlockPos().equals(target)));
  }

  private void use() {
    c.client(mc -> ((ActionAccess) (Object) mc).portalix$use());
  }

  private void attackClick() {
    c.client(mc -> ((ActionAccess) (Object) mc).portalix$attack());
  }
}
