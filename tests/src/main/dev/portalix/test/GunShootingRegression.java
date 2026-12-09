package dev.portalix.test;

import static dev.portalix.test.ServerRegressionSuite.check;

import dev.portalix.gun.GunFireTiming;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalixVariant;
import dev.portalix.item.PortalixIdentity;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.portal.PortalOwnedStatePayload;
import dev.portalix.network.portal.PortalStatePayload.Effects;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.server.PortalServerSession;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class GunShootingRegression implements ServerRegressionSuite.Scenario {
  private final RegressionWorld world;
  private final PortalServerSession session;
  private final boolean noGravity;
  private final UUID gun;
  private int started = -1;
  private int lastFireTick;
  private int phase;
  private GunAccessRegression access;

  GunShootingRegression(RegressionWorld world) {
    this.world = world;
    session = new PortalServerSession(world.level.getServer());
    noGravity = world.player.isNoGravity();
    var stack = new ItemStack(ModItems.gun(PortalixVariant.STANDARD));
    gun = PortalixIdentity.ensure(stack);
  }

  @Override
  public boolean tick() {
    if (access != null) return access.tick();
    int now = world.level.getServer().getTickCount();
    session.tick(world.level.getServer());
    if (started < 0) {
      world.player.setNoGravity(true);
      var stack = new ItemStack(ModItems.gun(PortalixVariant.STANDARD));
      stack.set(PortalixIdentity.ID.get(), gun);
      world.player.setItemSlot(EquipmentSlot.MAINHAND, stack);
      prepareWall(world);
      fire(GunCommand.FIRE_BLUE, 154.5);
      started = now;
      return false;
    }
    var links = PortalTopology.links(world.level).stream().filter(link -> link.gun().equals(gun)).toList();
    check(now - started < 100, "Portalix did not complete firing and reset: phase=" + phase
        + ", ticksSinceFire=" + (now - lastFireTick) + ", links=" + links);
    if (phase == 0) {
      if (now - lastFireTick < GunFireTiming.ACTION_COOLDOWN_TICKS) return false;
      fire(GunCommand.FIRE_ORANGE, 163.5);
      phase = 1;
      return false;
    }
    if (phase == 1) {
      if (links.isEmpty()) return false;
      check(links.size() == 2, "Two shots did not create a traversable portal pair");
      verifyLinkedSnapshots();
      session.handle(world.player, GunCommand.RESET);
      phase = 2;
      return false;
    }
    if (phase == 2) {
      check(links.isEmpty(), "Reset left the portal pair active");
      if (now - lastFireTick < GunFireTiming.ACTION_COOLDOWN_TICKS) return false;
      fire(GunCommand.FIRE_BLUE, 154.5);
      started = now;
      phase = 3;
      return false;
    }
    if (phase == 3) {
      if (now - lastFireTick < GunFireTiming.ACTION_COOLDOWN_TICKS) return false;
      fire(GunCommand.FIRE_ORANGE, 163.5);
      phase = 4;
      return false;
    }
    if (phase == 4) {
      if (links.isEmpty()) return false;
      check(links.size() == 2, "The gun could not create a new pair after reset");
      var support = PortalSurface.placementFootprint(links.getFirst().entrance().endpoint()).blocks().getFirst();
      world.block(support, Blocks.AIR.defaultBlockState());
      phase = 5;
      return false;
    }
    check(links.isEmpty(), "Breaking portal support left a traversable pair");
    session.clear();
    access = new GunAccessRegression(world);
    return false;
  }

  private void verifyLinkedSnapshots() {
    check(ModNetworking.canPlayerReceive(world.player, PortalOwnedStatePayload.TYPE),
        "The placement fixture must negotiate the portal ownership channel");
    var linked = linkedSnapshots();
    check(linked.size() == 1 && linked.getFirst().state().effects() == Effects.NORMAL && linked.getFirst().ownedMask() == 3,
        "An unchanged holder should receive one placement snapshot with both owned portals");

    session.handle(world.player, GunCommand.SYNC_STATE);
    linked = linkedSnapshots();
    check(linked.size() == 2 && linked.getLast().state().effects() == Effects.NONE && linked.getLast().ownedMask() == 3,
        "An explicit resync should resend the same portal ownership without placement effects");
  }

  private List<PortalOwnedStatePayload> linkedSnapshots() {
    world.channel.flushOutbound();
    world.channel.runPendingTasks();
    return world.channel.outboundMessages().stream()
        .filter(ClientboundCustomPayloadPacket.class::isInstance)
        .map(ClientboundCustomPayloadPacket.class::cast)
        .map(ClientboundCustomPayloadPacket::payload)
        .filter(PortalOwnedStatePayload.class::isInstance)
        .map(PortalOwnedStatePayload.class::cast)
        .filter(snapshot -> snapshot.state().gun().equals(gun)
            && snapshot.state().blue() != null && snapshot.state().orange() != null)
        .toList();
  }

  static void prepareWall(RegressionWorld world) {
    world.clear(new Vec3(160, 104, 152), 8);
    for (int x = 151; x <= 167; x++)
      for (int y = 101; y <= 107; y++)
        world.block(new BlockPos(x, y, 160), Blocks.STONE.defaultBlockState());
  }

  private void fire(GunCommand command, double x) {
    int now = world.level.getServer().getTickCount();
    check(started < 0 || now - lastFireTick >= GunFireTiming.ACTION_COOLDOWN_TICKS,
        "The firing scenario issued a command during cooldown: " + command + ", phase=" + phase);
    world.player.snapTo(x, 104 - world.player.getEyeHeight(), 152.5, 0, 0);
    world.player.setDeltaMovement(Vec3.ZERO);
    session.handle(world.player, command);
    lastFireTick = now;
  }

  @Override
  public void close() {
    try {
      if (access != null) access.close();
      else session.clear();
    } finally {
      world.player.setNoGravity(noGravity);
    }
  }
}
