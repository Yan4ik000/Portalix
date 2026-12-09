package dev.portalix.test.client;

import com.mojang.authlib.GameProfile;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.particle.PortalPickupParticle;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PickupFrames {
  private static boolean recording;
  private static boolean source;
  private static boolean destination;

  private PickupFrames() {}

  static void begin() {
    recording = true;
    source = destination = false;
  }

  static boolean arrived() { return source && destination; }
  static void end() { recording = false; }

  static void checkMovingCollector(Minecraft client, Entity item) {
    var collector = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "Pickup"));
    collector.setPos(client.player.position());
    var state = MinecraftRenderAccess.entityDispatcher(client).extractEntity(item, 1);
    var pickup = new PortalPickupParticle(client.level, state, collector, Vec3.ZERO,
        EntitySystemFixture.PICKUP_FLOOR, EntitySystemFixture.ORANGE);
    collector.setPos(EntitySystemFixture.PICKUP_FLOOR.add(0, .5, 0));
    for (int tick = 0; tick < 3; tick++) {
      for (int frame = 0; frame < 8; frame++) {
        var point = pickup.position(frame / 8f);
        ClientAssertions.check(point.distanceTo(EntitySystemFixture.PICKUP_FLOOR) < 1
            || point.distanceTo(EntitySystemFixture.ORANGE) < 1.5,
            "Moving the collector to the other side stretched the pickup route: " + point);
      }
      pickup.tick();
    }
  }

  public static void sample(double x, double y, double z) {
    if (!recording || PortalSceneManager.isPortalView()) return;
    var point = MinecraftRenderAccess.camera(Minecraft.getInstance()).position().add(x, y, z);
    boolean atFloor = point.distanceTo(EntitySystemFixture.PICKUP_FLOOR) < 1;
    boolean atWall = point.distanceTo(EntitySystemFixture.ORANGE) < 1.5;
    ClientAssertions.check(atFloor || atWall, "Pickup particle flew between the two portal locations: " + point);
    source |= atFloor;
    destination |= atWall;
  }
}
