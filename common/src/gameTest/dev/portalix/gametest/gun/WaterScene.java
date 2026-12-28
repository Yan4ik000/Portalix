package dev.portalix.gametest.gun;

import static dev.portalix.network.gun.GunCommand.*;
import static dev.portalix.gametest.gun.GunScenes.*;

import dev.portalix.carry.CarryBindings;
import dev.portalix.client.PortalixClient;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.world.PortalRain;
import dev.portalix.sound.GunSounds;
import java.util.UUID;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class WaterScene {
  private WaterScene() {}

  static void run(Course c, GunProbe probe) {
    platform(c, 8, 8, Blocks.SMOOTH_STONE);
    c.server(p -> {
      box(p.level(), Blocks.STONE_BRICKS, X - 4, Y - 3, Z + 2, X + 4, Y - 1, Z + 8);
      box(p.level(), Blocks.WATER, X - 3, Y - 2, Z + 3, X + 3, Y - 1, Z + 7);
      box(p.level(), Blocks.POLISHED_ANDESITE, X - 1, Y, Z + 8, X + 3, Y + 2, Z + 8);
    });
    var gun = equip(c, PortalGunVariant.STANDARD);
    c.startTiming("immersion");
    try {
      c.label("Dry gun");
      c.command(FIRE_BLUE);
      mask(c, gun, 1);
      int dry = stand(c, X, Y);
      grab(c, dry);
      c.ticks(10);
      c.command(RELEASE);
      dropped(c);
      remove(c, dry);
      c.command(RESET);
      mask(c, gun, 0);

      c.label("Gun stowed during immersion");
      moveGun(c, 0, 1);
      c.await("Gun put away", 50, () -> c.readClient(mc -> PortalixClient.displayedGun().isEmpty()));
      submerge(c, -1, gun);
      c.ticks(12);
      c.check(c.readServer(p -> GunMoisture.dryingSince(p.getInventory().getItem(1)) == GunMoisture.DRY),
          "Stowed gun remained dry underwater");
      surface(c);
      moveGun(c, 1, 0);
      c.await("Same gun drawn again", 50, () -> c.readClient(mc -> gun.equals(
          PortalGunIdentity.get(PortalixClient.displayedGun())) && !PortalixClient.localAnimation().isDrawing()));
      c.label("Water interrupts a grab");
      c.aim(new Vec3(X + 2.5, Y + 1.15, Z + 8), 10);
      c.command(FIRE_BLUE);
      mask(c, gun, 1);
      c.look(0, 0, 10);
      int carried = stand(c, X, Y);
      grab(c, carried);
      c.ticks(12);
      submerge(c, carried, gun);
      c.await("Gun submerged", 40, () -> c.readClient(mc ->
          GunMoisture.dryingSince(mc.player.getMainHandItem()) == GunMoisture.SUBMERGED));
      dropped(c);
      mask(c, gun, 0);
      remove(c, carried);
      c.ticks(5);

      c.label("Underwater lockout");
      int submerged = stand(c, X, Y - 2);
      probe.resetLights();
      int shots = probe.shots.size(), hits = probe.impacts.size();
      int normal = probe.count(GunSounds.FIRE_BLUE);
      blocked(c, gun, probe);
      c.check(probe.count(GunSounds.WET_FIRE_BLUE) > 0 && probe.count(GunSounds.FIRE_BLUE) == normal,
          "Underwater shot uses the wet sound only");
      c.check(probe.dark(), "No indicator particles under water");
      remove(c, submerged);

      surface(c);
      c.label("Drying");
      int ready = stand(c, X, Y);
      blocked(c, gun, probe);
      c.check(probe.shots.size() == shots && probe.impacts.size() == hits,
          "Blocked actions emitted no projectiles or impacts");
      c.await("Warning blink with calibration audio", 65,
          () -> probe.saw(0xff180a) && probe.count(GunSounds.DRYING_WARNING) > 0);
      c.photo("warning");
      c.await("Dark interval", 16, () -> state(c) == GunMoisture.Indicator.OFF);
      probe.resetLights();
      c.ticks(3);
      c.check(probe.dark(), "Warning LED switches off between pulses");
      c.await("Next red pulse", 22, () -> probe.saw(0xff180a));
      c.await("Ready indicator", 180, () -> probe.saw(0x20ff40));
      long elapsed = c.readServer(p -> p.level().getGameTime() - GunMoisture.dryingSince(p.getMainHandItem()));
      c.metric("readyTicks", elapsed);
      c.check(elapsed >= 200 && elapsed < 260 && state(c) == GunMoisture.Indicator.GREEN,
          "Green light appeared in the ready interval");
      int warnings = probe.count(GunSounds.DRYING_WARNING);
      c.check(warnings >= 2 && warnings <= 8, "Recurring calibration pulses");
      c.photo("ready");
      probe.resetLights();
      c.command(FIRE_BLUE);
      mask(c, gun, 1);
      c.await("Indicator changed to the portal color", 20,
          () -> probe.saw(PortalGunVariant.STANDARD.indicatorColor(false)));
      c.check(state(c) == GunMoisture.Indicator.NORMAL && warnings == probe.count(GunSounds.DRYING_WARNING),
          "Firing during the green interval cancels calibration");
      grab(c, ready);
      c.ticks(14);
      c.command(RELEASE);
      dropped(c);
      remove(c, ready);
      c.command(RESET);
      mask(c, gun, 0);
    } finally {
      c.stopTiming();
    }
    moveGun(c, 0, 1);
    try {
      PortalRain.check(c);
    } finally {
      moveGun(c, 1, 0);
    }
  }

  private static void blocked(Course c, UUID gun, GunProbe probe) {
    int shots = probe.count(FIRE_BLUE), grabs = probe.count(TOGGLE_GRAB);
    c.command(FIRE_BLUE);
    c.ticks(5);
    c.command(TOGGLE_GRAB);
    c.ticks(8);
    c.check(probe.count(FIRE_BLUE) == shots + 1 && probe.count(TOGGLE_GRAB) == grabs + 1,
        "Both blocked actions reached the server");
    dropped(c);
    mask(c, gun, 0);
  }

  private static void moveGun(Course c, int from, int to) {
    c.server(p -> {
      var inventory = p.getInventory();
      if (!inventory.getItem(to).isEmpty()) throw new AssertionError("Target slot must be empty");
      var stack = inventory.getItem(from);
      inventory.setItem(from, ItemStack.EMPTY);
      inventory.setItem(to, stack);
      p.inventoryMenu.broadcastChanges();
    });
  }

  private static GunMoisture.Indicator state(Course c) {
    return c.readClient(mc -> GunMoisture.indicator(GunMoisture.dryingSince(mc.player.getMainHandItem()),
        mc.level.getGameTime()));
  }

  private static int stand(Course c, int x, int y) {
    int id = c.readServer(p -> {
      var stand = new ArmorStand(p.level(), x + .5, y, p.getZ() + 1.55);
      if (!p.level().addFreshEntity(stand)) throw new AssertionError("Missing armor stand");
      return stand.getId();
    });
    c.await("Armor stand tracked", 40, () -> c.readClient(mc -> mc.level.getEntity(id) instanceof ArmorStand));
    return id;
  }

  private static void remove(Course c, int id) {
    c.server(p -> {
      var stand = p.level().getEntity(id);
      if (stand != null) stand.discard();
    });
  }

  private static void grab(Course c, int target) {
    c.command(TOGGLE_GRAB);
    c.await("Stand captured", 25, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) == target)
            && c.readClient(mc -> CarryBindings.heldEntityId(mc.level, mc.player.getId()) == target));
  }

  private static void dropped(Course c) {
    c.await("Grip released", 25, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) < 0)
            && c.readClient(mc -> !PortalixClient.localAnimation().isCarrying()));
  }

  private static void submerge(Course c, int target, UUID gun) {
    c.look(0, 13, 9);
    c.keys("forward");
    try {
      c.await("Walked to the pool edge", 35, () -> c.readClient(mc -> mc.player.getZ() >= Z + 2.65));
      if (target >= 0) {
        c.check(c.readClient(mc -> CarryBindings.heldEntityId(mc.level, mc.player.getId()) == target
            && PortalixClient.portals().activeMask(gun) == 1 && !mc.player.isInWater()),
            "Grip and portal still active on the dry edge");
      }
      c.await("Fell off the edge", 15, () -> c.readClient(mc -> mc.player.getY() < Y - .05));
    } finally {
      c.keys();
    }
    c.await("Head submerged", 60, () -> c.readClient(mc -> mc.player.isUnderWater()));
  }

  private static void surface(Course c) {
    c.teleport(X + .5, Y, Z + .5, 0, 0);
    c.await("Head above water", 20, () -> c.readClient(mc -> !mc.player.isUnderWater()));
  }
}
