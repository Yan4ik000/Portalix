package dev.portalix.gametest.gun;

import static dev.portalix.network.gun.GunCommand.*;

import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.gametest.Course;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PotatOS;
import dev.portalix.network.gun.GunCommandPayload;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** The dedicated server supplies the gun and firing lane through its console. */
final class ConnectionScene {
  static void run(Course c, GunProbe probe) {
    c.label("Join dedicated server");
    c.await("Server accepts gun commands", 100, () ->
        c.readClient(mc -> ClientNetworking.canServerReceive(GunCommandPayload.TYPE)));
    c.await("Standing on the firing platform", 200, () -> c.readClient(mc ->
        mc.player.position().distanceToSqr(.5, 64, .5) < .1 && mc.player.onGround()
            && mc.level.getBlockState(new BlockPos(0, 65, 8)).is(Blocks.QUARTZ_BLOCK)));
    c.await("Server supplied the standard gun with an identity", 100, () -> c.readClient(mc -> {
      var stack = mc.player.getMainHandItem();
      return stack.is(ModItems.gun(c.variant())) && PortalGunIdentity.get(stack) != null;
    }));
    var gun = c.readClient(mc -> PortalGunIdentity.get(mc.player.getMainHandItem()));
    c.await("Gun drawn", 80, () -> c.readClient(mc ->
        gun.equals(PortalGunIdentity.get(PortalixClient.displayedGun())) && !PortalixClient.localAnimation().isDrawing()));
    DedicatedInteraction.carry(c, probe, gun);
    c.startTiming("shots");
    try {
      openPortals(c, probe, gun);
    } finally {
      c.stopTiming();
    }
    DedicatedInteraction.projectile(c, gun);

    c.aim(new Vec3(-1.5, 65.62, 8), 8);
    var feet = walkToPlate(c, gun, p -> p.x > 2 && p.z < 5.5, 0, "exit");
    c.command(RESET);
    checkClosed(c, gun, feet);
    DedicatedTerrain.run(c, probe, gun);

    c.label("Install PotatOS from the recipe book");
    c.check(c.readClient(GunVersion::placeUpgrade), "Upgrade available in the recipe book");
    c.await("Server filled the crafting grid and preserved the gun identity", 100, () -> c.readClient(mc -> {
      var menu = mc.player.inventoryMenu;
      var result = menu.getSlot(0).getItem();
      return menu.getSlot(1).hasItem() && menu.getSlot(2).hasItem()
          && PotatOS.attached(result) && gun.equals(PortalGunIdentity.get(result));
    }));
  }

  private static void openPortals(Course c, GunProbe probe, UUID gun) {
    for (boolean orange : new boolean[]{false, true}) {
      c.label(orange ? "Secondary shot" : "Primary shot");
      shoot(c, probe, new Vec3(orange ? 2.5 : -1.5, 65, 8), orange);
      c.await("Gun state synchronized", 60, () -> c.readClient(mc ->
          PortalixClient.portals().activeMask(gun) == (orange ? 3 : 1)));
    }
    c.look(0, 0, 8);
    c.await("Both directions synchronized and ready", 120, () -> c.readClient(mc -> {
      var links = PortalTopology.links(mc.level);
      return links.stream().anyMatch(link -> link.gun().equals(gun) && links.contains(link.inverse())
          && PortalViewReadiness.checkAndNotifyReady(link));
    }));
    c.label("Both views open");
    c.await("Both portals show the opposite markers", 120, () -> GunPixels.portalMarkers(c.frame()));
    c.photo("linked");
  }

  static long shoot(Course c, GunProbe probe, Vec3 target, boolean orange) {
    c.aim(target, 10);
    c.mark(orange ? "secondary" : "primary");
    long fired = System.nanoTime();
    c.command(orange ? FIRE_ORANGE : FIRE_BLUE);
    c.await("Server reported shot and impact", 120, () -> !probe.shots.isEmpty() && !probe.impacts.isEmpty());
    var shot = probe.shots.remove();
    var impact = probe.impacts.remove();
    c.check(shot.endKind() == GunShotPayload.End.BLOCK && shot.end().distanceToSqr(target) < .25
        && shot.orange() == orange && impact.placed() && impact.orange() == orange
        && shot.sequence() == impact.sequence(), "Portal placed by this shot at " + target);
    return fired;
  }

  static Vec3 walkToPlate(Course c, UUID gun, Predicate<Vec3> reached, float yaw, String photo) {
    c.label("Walk through the blue portal");
    c.keys("forward");
    try {
      c.await("Walked out of the orange portal", 100, () -> c.readClient(mc -> {
        var crossing = EntityPortalState.of(mc.player).lastCrossing();
        return crossing != null && crossing.link().gun().equals(gun) && reached.test(mc.player.position());
      }));
    } finally {
      c.keys();
    }
    // Pressure plates are activated on the server. A client-only crossing cannot power one at the exit.
    c.await("Server confirmed the landing under the stationary player", 80, () -> c.readClient(mc -> {
      var state = mc.level.getBlockState(mc.player.blockPosition());
      return state.is(Blocks.STONE_PRESSURE_PLATE) && state.getValue(BlockStateProperties.POWERED)
          && mc.player.getDeltaMovement().horizontalDistanceSqr() < 1E-5;
    }));
    var feet = c.readClient(mc -> mc.player.position());
    c.metric(photo + "Position", feet.toString());
    c.look(yaw, 20, 10);
    c.photo(photo);
    return feet;
  }

  static void checkClosed(Course c, UUID gun, Vec3 feet) {
    c.await("Both portals closed", 60, () -> c.readClient(mc ->
        PortalixClient.portals().activeMask(gun) == 0
            && PortalTopology.links(mc.level).stream().noneMatch(link -> link.gun().equals(gun))));
    c.check(c.readClient(mc -> mc.player.position().distanceToSqr(feet) < .01),
        "Closing the pair leaves the player at the exit");
  }
}
