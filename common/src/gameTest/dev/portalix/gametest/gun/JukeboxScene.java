package dev.portalix.gametest.gun;

import static dev.portalix.gametest.gun.GunScenes.*;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class JukeboxScene {
  private static final int FAR = X + 320;

  private JukeboxScene() {}

  static void run(Course c, GunProbe probe) {
    c.server(p -> {
      for (int center : new int[]{X, FAR}) {
        box(p.level(), Blocks.AIR, center - 8, Y, Z - 8, center + 8, Y + 7, Z + 8);
        box(p.level(), Blocks.STONE, center - 8, Y - 1, Z - 8, center + 8, Y - 1, Z + 8);
        box(p.level(), Blocks.STONE, center - 3, Y, Z + 4, center + 3, Y + 3, Z + 4);
      }
    });
    // Keep the gun crosshair above the sign seen through the portal.
    c.teleport(X + .5, Y, Z + .5, 0, 0);
    var gun = equip(c, PortalGunVariant.STANDARD);
    var link = c.readServer(p -> {
      // Gun drawing can outlast the temporary tickets from the stage setup.
      p.level().getChunk(FAR >> 4, (Z + 4) >> 4);
      return Portals.pair(p, endpoint(p.level(), X), endpoint(p.level(), FAR));
    });
    mask(c, gun, 3);
    c.await("Remote stage rendered", 300, () -> c.readClient(mc -> PortalSceneManager.hasRenderedView(link)));
    var eye = c.readClient(mc -> mc.player.getEyePosition());
    for (int offset : new int[]{0, 4}) {
      var pos = new BlockPos(FAR + offset, Y, Z + 2);
      var target = link.transform().inversePoint(Vec3.atCenterOf(pos));
      boolean visible = PortalAperture.crossing(link, eye, target.subtract(eye)).isPresent();
      c.check(visible == (offset == 0), "Jukebox sightline through aperture at offset " + offset);
      var sign = new BlockPos(FAR, Y, Z + 2);
      if (!visible) directionSign(c, sign);
      try {
        play(c, probe, pos, visible ? "visible" : "off-axis", List.of(link));
      } finally {
        if (!visible) c.server(p -> p.level().removeBlock(sign, false));
      }
    }
    var nearby = new BlockPos(X + 1, Y, Z + 3);
    c.check(eye.distanceTo(Vec3.atCenterOf(nearby)) < eye.distanceTo(link.entrance().endpoint().center()),
        "Local jukebox is closer to the listener than the portal");
    play(c, probe, nearby, "nearby", List.of());
    c.command(GunCommand.RESET);
    mask(c, gun, 0);
  }

  private static void directionSign(Course c, BlockPos pos) {
    // The standing sign faces south toward the exit. From the portal, east is to the right.
    c.server(p -> {
      var level = p.level();
      level.setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, 0));
      var sign = (SignBlockEntity) level.getBlockEntity(pos);
      DirectionSign.write(sign, Component.literal("Jukebox here"), Component.literal("---->"));
      sign.setChanged();
      level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), 3);
    });
    c.await("Jukebox direction sign on the remote platform", 80, () -> c.readClient(mc ->
        mc.level.getBlockEntity(pos) instanceof SignBlockEntity sign
            && DirectionSign.arrow(sign).getString().equals("---->")));
  }

  private static PortalEndpoint endpoint(Level level, int x) {
    return new PortalEndpoint(level.dimension(), new Vec3(x + .5, Y + 1, Z + 4),
        new Vec3(0, 0, -1), new Vec3(0, 1, 0), 1, 2);
  }

  private static void play(Course c, GunProbe probe, BlockPos pos, String name, List<PortalLink> route) {
    c.label("Jukebox: " + name);
    c.startTiming(name);
    try {
      c.server(p -> p.level().setBlockAndUpdate(pos, Blocks.JUKEBOX.defaultBlockState()));
      c.await("Jukebox delivered", 100, () -> c.readClient(mc -> mc.level.getBlockState(pos).is(Blocks.JUKEBOX)));
      c.ticks(6);
      if (name.equals("off-axis")) c.photo("direction");
      probe.startDisc(pos, route);
      c.server(p -> {
        var jukebox = (JukeboxBlockEntity) p.level().getBlockEntity(pos);
        jukebox.setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
        if (!jukebox.getSongPlayer().isPlaying()) throw new AssertionError("Record did not start");
      });
      c.await("Audible disc in OpenAL: " + name, 80, () -> probe.disc().samples() > 0);
      c.ticks(70);
      var disc = probe.disc();
      c.metric(name + "SimultaneousSources", disc.simultaneous());
      c.metric(name + "PeakGain", disc.gain());
      c.metric(name + "AudioUpdates", disc.samples());
      c.metric(name + "AudiblePosition", disc.position().toString());
      c.check(disc.simultaneous() == 1, "Exactly one concurrent OpenAL source for " + name + " disc");
      c.check(disc.samples() > 10 && disc.correctRoute(), "Sustained OpenAL playback on the expected route");
      if (!route.isEmpty()) {
        var link = route.getFirst();
        var eye = c.readClient(mc -> mc.player.getEyePosition());
        var delta = disc.position().subtract(eye);
        double fraction = (link.entrance().endpoint().center().z - eye.z) / delta.z;
        var bend = eye.add(delta.scale(fraction));
        // Off-axis sound bends at the edge. Test its bearing and the full path length,
        // allowing for the float precision of AL_POSITION.
        var offset = bend.subtract(link.entrance().endpoint().center());
        c.check(fraction > 0 && fraction < 1 && Math.abs(offset.x) <= .501 && Math.abs(offset.y) <= 1.001,
            "The distant disc is heard through the entrance");
        double length = eye.distanceTo(bend) + link.transform().point(bend).distanceTo(Vec3.atCenterOf(pos));
        c.check(Math.abs(delta.length() - length) < .01, "Audible distance follows the portal path");
      } else {
        c.check(disc.position().distanceTo(Vec3.atCenterOf(pos)) < .001,
            "Nearby sound stays on its original source");
      }
    } finally {
      probe.endDisc();
      c.server(p -> {
        if (p.level().getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox) jukebox.setTheItem(ItemStack.EMPTY);
        p.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
      });
      c.stopTiming();
    }
  }
}
