package dev.portalix.gametest.world;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Facing south, the two portal planes are nine blocks apart along Z and six along X. */
final class Arena implements AutoCloseable {
  static final double IN = 24.5;
  static final double OUT = 30.5;
  static final Vec3 FRONT = new Vec3(IN, 81, 5);
  static final Vec3 BACK = new Vec3(OUT, 81, -4);
  private final ArrayList<Integer> spawned = new ArrayList<>();
  final Course c;
  final UUID gun;

  Arena(Course course, boolean armed) {
    c = course;
    c.server(player -> {
      var level = player.level();
      fill(level, 16, 80, -11, 38, 86, 11, Blocks.AIR);
      fill(level, 16, 79, -11, 38, 79, 11, Blocks.STONE);
    });
    c.teleport(IN, 80, .5, 0, 0);
    c.await("Arena floor loaded", 200, () -> c.readClient(mc ->
        mc.level.getBlockState(new BlockPos(24, 79, 0)).is(Blocks.STONE)));
    if (!armed) {
      gun = UUID.randomUUID();
      c.await("Empty hand", 60, () -> c.readClient(mc -> mc.player.getMainHandItem().isEmpty()));
      return;
    }
    c.equip(c.variant());
    gun = c.readServer(player -> PortalGunIdentity.get(player.getMainHandItem()));
    c.check(gun != null && c.readClient(mc -> gun.equals(PortalGunIdentity.get(mc.player.getMainHandItem()))),
        "Equipped gun has a synchronized identity");
  }

  static void fill(Level level, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
    for (var pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) {
      if (!level.getBlockState(pos).is(block)) level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }

  void pillars() {
    c.server(player -> {
      fill(player.level(), 24, 80, 5, 24, 81, 5, Blocks.IRON_BLOCK);
      fill(player.level(), 30, 80, -5, 30, 81, -5, Blocks.GOLD_BLOCK);
    });
    c.await("Both pillars delivered", 80, () -> c.readClient(mc ->
        mc.level.getBlockState(new BlockPos(24, 81, 5)).is(Blocks.IRON_BLOCK)
        && mc.level.getBlockState(new BlockPos(30, 81, -5)).is(Blocks.GOLD_BLOCK)));
  }

  PortalLink pair() {
    var link = c.readServer(player -> {
      var dimension = player.level().dimension();
      Vec3 up = new Vec3(0, 1, 0);
      return Portals.pair(player, gun, c.variant(),
          new PortalEndpoint(dimension, FRONT, new Vec3(0, 0, -1), up, 1, 2),
          new PortalEndpoint(dimension, BACK, new Vec3(0, 0, 1), up, 1, 2));
    });
    awaitPair(link);
    return link;
  }

  void awaitPair(PortalLink link) {
    c.await("Both directions synchronized", 100, () -> c.readClient(mc -> {
      var links = PortalTopology.links(mc.level);
      return links.contains(link) && links.contains(link.inverse()) && PortalViewReadiness.checkAndNotifyReady(link);
    }));
  }

  void openPair() {
    var link = pair();
    c.await("Both apertures fully open", 120, () -> c.readClient(mc ->
        PortalixClient.portals().apertureScale(link) == 1
            && PortalixClient.portals().apertureScale(link.inverse()) == 1));
  }

  void mask(int mask) {
    c.await("Server and client agree on portal mask " + mask, 100, () ->
        c.readServer(p -> Portals.registry().hudMask(gun) == mask)
            && c.readClient(mc -> PortalixClient.portals().activeMask(gun) == mask));
  }

  int spawn(String type, Vec3 at, Consumer<Entity> configure) {
    int id = c.readServer(player -> {
      var level = (ServerLevel) player.level();
      var entity = Spawns.create(type, level);
      entity.setPos(at.x, at.y, at.z);
      if (entity instanceof Mob mob) {
        mob.setNoAi(true);
        mob.setPersistenceRequired();
      }
      configure.accept(entity);
      if (!level.addFreshEntity(entity)) throw new AssertionError("Could not spawn " + type);
      return entity.getId();
    });
    spawned.add(id);
    c.await(type + " reaches client", 40, () -> c.readClient(mc -> mc.level.getEntity(id) != null));
    return id;
  }

  void hand(ItemStack stack) {
    c.server(player -> {
      player.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
      player.inventoryMenu.broadcastChanges();
    });
    c.await("Main hand synchronized", 40, () -> c.readClient(mc -> {
      var held = mc.player.getMainHandItem();
      return stack.isEmpty() ? held.isEmpty() : held.is(stack.getItem());
    }));
  }

  void discard(int id) {
    c.server(player -> {
      Entity entity = player.level().getEntity(id);
      if (entity != null) entity.discard();
    });
    spawned.remove(Integer.valueOf(id));
  }

  @Override
  public void close() {
    c.keys();
    c.server(player -> {
      Portals.registry().clear(gun);
      for (int id : spawned) {
        Entity entity = player.level().getEntity(id);
        if (entity != null) entity.discard();
      }
      fill(player.level(), 16, 79, -11, 38, 86, 11, Blocks.AIR);
    });
  }
}
