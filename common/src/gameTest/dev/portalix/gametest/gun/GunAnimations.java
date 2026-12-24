package dev.portalix.gametest.gun;

import static dev.portalix.client.gun.animation.GunAnimationClip.DRY_FIRE;
import static dev.portalix.client.gun.animation.GunAnimationClip.FIRE;
import static dev.portalix.client.gun.animation.GunAnimationClip.GRAB;
import static dev.portalix.network.gun.GunCommand.*;
import static dev.portalix.gametest.gun.GunProbe.Response.EMPTY;
import static dev.portalix.gametest.gun.GunProbe.Response.REJECT;

import dev.portalix.client.PortalixClient;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.gametest.Course;
import dev.portalix.sound.GunSounds;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class GunAnimations {
  private GunAnimations() {}

  static void run(Course c, GunProbe probe) {
    GunScenes.platform(c, 7, 7, Blocks.SMOOTH_STONE);
    var gun = GunScenes.equip(c, PortalGunVariant.STANDARD);
    probe.response = GunProbe.Response.FIRE;
    c.label("Walking with the portal gun");
    c.startTiming("walk");
    try {
      var start = position(c);
      var idle = c.frame();
      for (String key : new String[]{"forward", "back", "left", "right"}) {
        var before = position(c);
        c.keys(key);
        c.ticks(10);
        if (key.equals("forward")) {
          var moving = c.frame();
          c.check(GunPixels.changedHand(idle, moving) > 300, "The view model moves while walking");
        }
        c.keys();
        c.ticks(5);
        Vec3 delta = position(c).subtract(before);
        double distance = switch (key) {
          case "forward" -> delta.z;
          case "back" -> -delta.z;
          case "left" -> delta.x;
          default -> -delta.x;
        };
        c.check(distance > 1 && distance < 4.5, "Walking " + key + " moved " + distance + " blocks");
      }
      c.check(position(c).distanceTo(start) < .85, "Returned to the starting point");
    } finally {
      c.keys();
      c.stopTiming();
    }

    c.startTiming("actions");
    try {
      c.label("Single shots");
      single(c, probe, false);
      c.label("Rejected shots");
      single(c, probe, true);
      c.label("Rapid fire");
      probe.response = GunProbe.Response.FIRE;
      int burstInterval = Math.max(7, GunFireTiming.ACTION_COOLDOWN_TICKS + 1);
      for (var cmd : new GunCommand[]{FIRE_BLUE, FIRE_ORANGE}) {
        for (int i = 0; i < 3; i++) {
          c.command(cmd);
          c.ticks(i == 2 ? 20 : burstInterval);
        }
      }
      for (int i = 0; i < 4; i++) {
        c.command(FIRE_BLUE);
        c.ticks(burstInterval);
        c.command(FIRE_ORANGE);
        c.ticks(burstInterval);
      }
      c.await("All 18 fire animations and both sounds", 20, () ->
          probe.count(FIRE) == 18 && probe.count(GunSounds.FIRE_BLUE) == 9
              && probe.count(GunSounds.FIRE_ORANGE) == 9);
      c.label("Grab, hold and release");
      probe.response = GunProbe.Response.GRAB;
      c.command(TOGGLE_GRAB);
      c.await("Grab animation and intro", 30,
          () -> probe.count(GRAB) == 1 && probe.count(GunSounds.HOLD_INTRO) == 1);
      c.ticks(160);
      c.await("Hold sample offset wrapped on the playing OpenAL source", 40, probe::loopingHold);
      c.check(c.readClient(mc -> PortalixClient.localAnimation().isCarrying()),
          "Holding continues through the audio loop");
      var held = c.frame();
      probe.response = GunProbe.Response.RELEASE;
      c.command(RELEASE);
      c.await("Release sound and animation", 30, () -> probe.count(GunSounds.RELEASE) == 1
          && !c.readClient(mc -> PortalixClient.localAnimation().isCarrying()));
      c.ticks(16);
      c.check(GunPixels.changedHand(held, c.frame()) > 300, "The claws return from their holding pose");
      c.label("Failed grabs");
      probe.response = EMPTY;
      for (int i = 1; i <= 3; i++) {
        c.command(TOGGLE_GRAB);
        c.ticks(16);
        c.check(probe.count(DRY_FIRE) == i && probe.count(GunSounds.GRAB_FAILED) == i,
            "Failed grab " + i + " played the dry animation and sound");
      }
      c.check(probe.shots.isEmpty() && probe.impacts.isEmpty() && probe.dark(),
          "No shot particles, impacts or powered indicator in the isolated animation test");
      GunScenes.mask(c, gun, 0);
    } finally {
      c.stopTiming();
    }
  }

  private static Vec3 position(Course c) {
    return c.readClient(mc -> mc.player.position());
  }

  private static void single(Course c, GunProbe probe, boolean rejected) {
    probe.response = rejected ? REJECT : GunProbe.Response.FIRE;
    for (var cmd : new GunCommand[]{FIRE_BLUE, FIRE_ORANGE}) {
      int fire = probe.count(FIRE);
      var sound = cmd == FIRE_BLUE ? GunSounds.FIRE_BLUE : GunSounds.FIRE_ORANGE;
      int shots = probe.count(sound);
      int misses = probe.count(GunSounds.INVALID);
      var idle = c.frame();
      c.command(cmd);
      c.await("Recoil", 12, () -> probe.count(FIRE) > fire);
      c.ticks(2);
      c.check(GunPixels.changedHand(idle, c.frame()) > 300, "Visible recoil on " + cmd);
      c.ticks(16);
      c.check(probe.count(sound) == shots + 1 && probe.count(GunSounds.INVALID) == misses + (rejected ? 1 : 0),
          "Correct sound response to " + cmd + ", rejected=" + rejected);
    }
  }
}
