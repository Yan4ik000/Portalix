package dev.portalix.gametest.movement;

import static dev.portalix.gametest.movement.Stage.*;

import dev.portalix.api.PortalColor;
import dev.portalix.portal.physics.PortalExitVelocity;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.world.InboundLag;
import dev.portalix.gametest.world.Spawns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

final class Momentum {
  private static final int ENTRY = X + 16;
  private static final int EXIT = ENTRY + 32;

  private Momentum() {}

  static void flight(Course c) {
    var failures = new ArrayList<Throwable>();
    try {
      part(c, "minimum-impulse", GameType.CREATIVE, () -> bounce(c), failures);
      part(c, "fall-damage", GameType.SURVIVAL, () -> fall(c), failures);
      for (int height : new int[] {6, 3})
        part(c, "free-fall-" + height, GameType.SURVIVAL, () -> freeFall(c, height), failures);
      part(c, "elytra", GameType.SURVIVAL, () -> glide(c), failures);
      part(c, "ceiling-impact", GameType.SURVIVAL, () -> slam(c), failures);
    } finally {
      revive(c);
      c.server(player -> {
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.setGameMode(GameType.CREATIVE);
      });
    }
    if (!failures.isEmpty()) {
      var error = new AssertionError("Failed physics checks: " + failures.size());
      failures.forEach(error::addSuppressed);
      throw error;
    }
  }

  private static void revive(Course c) {
    if (c.readServer(p -> p.isAlive())) return;
    c.await("death synchronized", 60, () -> c.readClient(mc -> !mc.player.isAlive()));
    c.client(mc -> mc.player.respawn());
    c.await("respawn after impact", 120, () -> c.readClient(mc -> mc.player != null && mc.player.isAlive()));
  }

  private static void part(Course c, String name, GameType mode, Runnable run, List<Throwable> failures) {
    try {
      revive(c);
      c.server(player -> {
        Portals.registry().clearAll();
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.setGameMode(mode);
        player.setHealth(player.getMaxHealth());
        player.resetFallDistance();
      });
      platforms(c);
      c.await("game mode " + mode, 60, () -> c.readClient(mc -> mc.gameMode.getPlayerMode() == mode));
      run.run();
      c.metric(name, "passed");
    } catch (AssertionError | CompletionException error) {
      failures.add(error);
      c.metric(name, error.toString());
    }
  }

  private static void platforms(Course c) {
    c.server(player -> {
      platform(player.level(), ENTRY, Y);
      platform(player.level(), EXIT, Y);
    });
  }

  private static void bridge(Course c, int height) {
    c.server(player -> fill(player.level(), Blocks.GOLD_BLOCK, ENTRY - 2, Y + height - 1, Z - 1,
        ENTRY, Y + height - 1, Z));
    c.teleport(ENTRY + .5, Y + height, Z, 0, 88);
  }

  private static void drop(Course c, int height) {
    c.server(player -> fill(player.level(), Blocks.AIR, ENTRY - 2, Y + height - 1, Z - 1,
        ENTRY, Y + height - 1, Z));
  }

  private static void bounce(Course c) {
    bridge(c, 10);
    var link = install(c, horizontal(ENTRY, Y, false, NORTH), horizontal(EXIT, Y, false, NORTH));
    try {
      ready(c, link);
      measure(c, "minimum-impulse", "Floor to floor: minimum exit velocity", () -> {
        var speeds = new ArrayList<Double>();
        double minimum = PortalExitVelocity.playerFloorExitSpeed(.08, .98);
        c.ticks(6);
        drop(c, 10);
        // Crossing velocities contain the sub-tick gravity correction. Remove it to
        // compare speeds at the plane instead of speeds at different tick boundaries.
        int atMinimum = 0;
        for (int pass = 0; pass < 25 && atMinimum < 2; pass++) {
          var route = pass % 2 == 0 ? link : link.inverse();
          var event = crossed(c, route, 80);
          double speed = event.velocity().y - .08 * (event.moveFraction() - .5);
          speeds.add(speed);
          c.check(speed >= minimum - .015, "Upward impulse " + speed + " at pass " + pass);
          atMinimum = speed < minimum + .025 ? atMinimum + 1 : 0;
          confirmed(c, route);
        }
        c.metric("verticalExitSpeeds", speeds);
        c.check(atMinimum == 2 && speeds.getFirst() > minimum + .2,
            "Drop converged to a sustained nonzero floor impulse");
      });
    } finally {
      // Move away from the aperture before closing it under the player.
      c.teleport(ENTRY + 3.5, Y, Z - 3, 0, 0);
      reset(c, link);
    }
  }

  private static void fall(Course c) {
    c.server(p -> fill(p.level(), Blocks.SMOOTH_STONE, EXIT - 2, Y - 1, Z - 42, EXIT + 2, Y - 1, Z));
    bridge(c, 30);
    var link = install(c, horizontal(ENTRY, Y, false, NORTH), wall(EXIT, Y + 5));
    try {
      ready(c, link);
      measure(c, "fall-damage", "Thirty-block drop, five-block landing", () -> {
        c.ticks(6);
        float before = c.readServer(p -> p.getHealth());
        drop(c, 30);
        var event = crossed(c, link, 100);
        confirmed(c, link);
        c.check(event.velocity().dot(NORTH) > 1 && Math.abs(event.velocity().y) < .15,
            "Downward speed converted to horizontal motion");
        var trajectory = new ArrayList<Map<String, Object>>();
        c.metric("landingPath", trajectory);
        c.await("landing after wall exit", 70, () -> c.readServer(p -> {
          trajectory.add(Map.of("tick", p.level().getGameTime(), "y", p.getY(), "z", p.getZ(),
              "fallDistance", p.fallDistance, "ground", p.onGround(), "health", p.getHealth()));
          return !p.isAlive() || p.onGround() && p.getX() > EXIT - 2 && p.getY() <= Y + .01;
        }));
        float damage = before - c.readServer(p -> p.getHealth());
        c.metric("landingDamage", damage);
        c.ticks(15);
        // The exact rounding of damage and final ground-contact tick differs by version.
        c.check(damage >= 1 && damage <= 3 && damage < before, "Only the short fall caused damage: " + damage);
      });
    } finally {
      reset(c, link);
    }
  }

  private static void freeFall(Course c, int height) {
    c.teleport(ENTRY + 3.5, Y, Z - 3, 0, 0);
    var launchPad = horizontal(EXIT + 4, Y, false, NORTH);
    c.server(p -> mount(p.level(), launchPad));
    var link = install(c, horizontal(ENTRY, Y, false, NORTH), horizontal(ENTRY, Y + height, true, NORTH));
    try {
      ready(c, link);
      measure(c, "free-fall-" + height, "Continuous fall between portals " + height + " blocks apart", () -> {
        c.teleport(ENTRY + .5, Y + 1, Z, 0, 90);
        crossed(c, link, 40);
        confirmed(c, link);
        falling(c, 500, 3.8);
        c.photo("free-fall-" + height);
        if (height == 6) {
          // At vanilla terminal speed the player's swept height is just under six blocks.
          launch(c, new Vec3(0, -5.5, 0));
          falling(c, 600, 4.5);
        }
        try (var lag = new InboundLag(c, 250)) {
          c.await("move the ceiling portal during entry", 40, () -> c.readServer(p -> {
            double y = p.getY();
            if (height == 6 ? y >= Y : y < Y || p.getBoundingBox().maxY >= Y + height) return false;
            c.metric("redirectSpeed" + height, -p.getDeltaMovement().y);
            if (!Portals.registry().apply(p, link.gun(), PortalColor.ORANGE, launchPad, link.exit().variant(), p::isAlive))
              throw new AssertionError("Could not move the ceiling portal to the launch pad");
            if (p.getY() != y) throw new AssertionError("Player expelled from the unchanged entrance");
            return true;
          }));
          c.await("upward launch through the relocated exit", 30, () -> {
            double velocity = c.readClient(mc -> mc.player.getDeltaMovement().y);
            return c.readServer(p -> {
              if (p.onGround() || p.getHealth() < p.getMaxHealth())
                throw new AssertionError("Impact during exit change at " + p.position() + ", velocity=" + velocity);
              return Math.abs(p.getX() - launchPad.center().x) < .5 && p.getY() > Y + 5 && velocity > 3;
            });
          });
          c.metric("launchSpeed" + height, c.readClient(mc -> mc.player.getDeltaMovement().y));
        }
      });
    } finally {
      if (c.readServer(p -> p.isAlive())) c.teleport(ENTRY + 3.5, Y, Z - 3, 0, 0);
      reset(c, link);
      c.server(p -> fill(p.level(), Blocks.AIR, ENTRY, Y + height, Z - 1, ENTRY, Y + height, Z));
    }
  }

  private static void falling(Course c, int distance, double minimumSpeed) {
    c.await("continuous fall for " + distance + " blocks", 250, () -> {
      double speed = c.readClient(mc -> -mc.player.getDeltaMovement().y);
      return c.readServer(p -> {
        if (p.onGround() || p.getHealth() < p.getMaxHealth() || speed <= 0)
          throw new AssertionError("Unexpected landing at y=" + p.getY() + ", speed=" + speed
              + ", fall=" + p.fallDistance + ", health=" + p.getHealth());
        return speed > minimumSpeed && p.fallDistance > distance;
      });
    });
  }

  private static void glide(Course c) {
    int altitude = Y + 24;
    var stand = new BlockPos(ENTRY, altitude + 2, Z - 6);
    c.server(player -> {
      player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
      player.level().setBlockAndUpdate(stand, Blocks.GOLD_BLOCK.defaultBlockState());
    });
    c.teleport(ENTRY + .5, altitude + 3, Z - 5.5, 0, -2);
    var link = install(c, wall(ENTRY, altitude), wall(EXIT, altitude));
    try {
      ready(c, link);
      c.await("elytra equipped", 60, () -> c.readClient(mc -> mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)));
      measure(c, "elytra", "Elytra speed and steering", () -> {
        c.ticks(7);
        c.server(player -> player.level().setBlockAndUpdate(stand, Blocks.AIR.defaultBlockState()));
        // Vanilla cancels a glide initiated on the ground. Open the wings midair.
        c.await("airborne above the entrance", 30, () -> c.readClient(mc ->
            !mc.player.onGround() && mc.player.getY() < altitude + 1.8));
        c.server(player -> {
          player.startFallFlying();
          player.setDeltaMovement(0, 0, 1.25);
        });
        c.client(mc -> {
          mc.player.startFallFlying();
          mc.player.setDeltaMovement(0, 0, 1.25);
        });
        c.await("elytra deployed on both sides", 6, () -> c.readClient(mc -> mc.player.isFallFlying())
            && c.readServer(player -> player.isFallFlying()));
        var event = crossed(c, link, 30);
        confirmed(c, link);
        double speed = event.velocity().horizontalDistance();
        c.metric("glideExitSpeed", speed);
        c.check(speed > 1.05 && speed < 1.35 && event.velocity().z < 0, "Flight retained heading and speed");
        c.look(155, -6, 10);
        c.check(c.readClient(mc -> mc.player.isFallFlying() && mc.player.getDeltaMovement().x < -.08)
            && c.readServer(player -> player.isFallFlying()), "Elytra flight continued and responded to steering");
      });
    } finally {
      c.teleport(ENTRY + .5, Y, Z - 5, 0, 0);
      c.server(player -> player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
      reset(c, link);
    }
  }

  private static void slam(Course c) {
    c.server(p -> fill(p.level(), Blocks.ICE, ENTRY - 1, Y - 1, Z - 12, ENTRY + 1, Y - 1, Z - 1));
    c.teleport(ENTRY + .5, Y, Z - 8, 0, 0);
    var link = install(c, wall(ENTRY, Y), horizontal(EXIT, Y + 3, true, NORTH));
    try {
      ready(c, link);
      measure(c, "ceiling-impact", "Ice launch and ceiling impact", () -> {
        c.ticks(8);
        launch(c, new Vec3(0, 0, 4.5));
        var event = crossed(c, link, 35);
        confirmed(c, link);
        c.check(event.velocity().y < -3 && event.velocity().horizontalDistance() < .25,
            "Horizontal momentum redirected downwards");
        var ceiling = link.exit().endpoint().center();
        c.await("impact on the floor directly under the ceiling exit", 35, () -> c.readServer(p ->
            p.onGround() && Math.abs(p.getY() - Y) < .01
                && Math.abs(p.getX() - ceiling.x) < .5 && Math.abs(p.getZ() - ceiling.z) < 1
                && p.level().getBlockState(BlockPos.containing(p.getX(), Y - 1, p.getZ())).is(Blocks.SMOOTH_STONE)));
        c.metric("ceilingImpactPosition", c.readServer(p -> List.of(p.getX(), p.getY(), p.getZ())));
        c.ticks(10);
        float health = c.readServer(p -> p.getHealth());
        c.metric("ceilingImpactHealth", health);
        c.metric("ceilingExitSpeed", event.velocity().y);
        c.photo("ceiling-impact");
        c.check(health <= 0, "Expected a lethal impact from three blocks, remaining health " + health);
      });
    } finally {
      reset(c, link);
    }
  }

  static void rails(Course c) {
    int x = X + 48;
    c.server(player -> {
      for (int at : new int[] {x, FAR}) {
        platform(player.level(), at, Y);
        fill(player.level(), Blocks.REDSTONE_BLOCK, at, Y - 1, Z - 16, at, Y - 1, Z - 1);
        for (int z = Z - 16; z < Z; z++)
          player.level().setBlockAndUpdate(new BlockPos(at, Y, z), Blocks.POWERED_RAIL.defaultBlockState()
              .setValue(PoweredRailBlock.SHAPE, RailShape.NORTH_SOUTH).setValue(PoweredRailBlock.POWERED, true));
      }
    });
    c.teleport(x + .5, Y + .1, Z - 7.5, 0, 18);
    // The rail directly in front of a wall portal is intentionally retained by the placement rules.
    var link = c.readServer(player -> {
      for (int at : new int[] {x, FAR}) fill(player.level(), Blocks.QUARTZ_BLOCK, at, Y, Z, at, Y + 1, Z);
      return Portals.pair(player, wall(x, Y), wall(FAR, Y));
    });
    try {
      ready(c, link);
      measure(c, "powered-rails", "Riding a minecart through distant portals", () -> {
        int id = c.readServer(player -> {
          var level = (ServerLevel) player.level();
          var cart = Spawns.create("minecart", level);
          cart.setPos(x + .5, Y + .0625, Z - 7.5);
          if (!level.addFreshEntity(cart) || !player.startRiding(cart)) throw new AssertionError("Cannot mount minecart");
          cart.setDeltaMovement(0, 0, .15);
          return cart.getId();
        });
        c.await("minecart reached exit track", 200, () -> c.readServer(p -> {
          var cart = p.getVehicle();
          if (cart == null || cart.getId() != id || cart.getX() < FAR - 1 || cart.getZ() > Z - 3) return false;
          var crossing = EntityPortalState.of(cart).lastCrossing();
          return crossing != null && crossing.link().equals(link);
        }));
        c.await("client and cart synchronized", 40, () -> c.readClient(mc ->
            mc.player.isPassenger() && mc.player.getVehicle().getId() == id && mc.player.getX() > FAR - 1));
        c.check(c.readServer(player -> {
          var cart = player.getVehicle();
          return cart != null && cart.getDeltaMovement().z < -.1
              && player.level().getBlockState(cart.blockPosition()).is(Blocks.POWERED_RAIL);
        }), "The same cart continued along powered rails with its passenger");
        c.ticks(8);
      });
    } finally {
      c.server(player -> {
        var cart = player.getVehicle();
        player.stopRiding();
        if (cart != null) cart.discard();
      });
      reset(c, link);
    }
  }
}
