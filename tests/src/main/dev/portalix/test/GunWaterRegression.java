package dev.portalix.test;

import static dev.portalix.test.ServerRegressionSuite.check;
import static dev.portalix.test.ServerRegressionSuite.near;

import com.mojang.serialization.JsonOps;
import dev.portalix.carry.CarryBindings;
import dev.portalix.gun.GunMoisture;
import dev.portalix.gun.GunMuzzle;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalixIdentity;
import dev.portalix.item.PortalixVariant;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.network.gun.GunEventPayload;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.PortalImpactPayload;
import dev.portalix.network.portal.PortalOwnedStatePayload;
import dev.portalix.network.portal.PortalStatePayload.Effects;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.placement.BlockPortalPlacement;
import dev.portalix.server.PortalServerEvents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class GunWaterRegression implements ServerRegressionSuite.Scenario {
  private final RegressionWorld world;
  private final ItemStack gun = new ItemStack(ModItems.gun(PortalixVariant.STANDARD));
  private final ItemStack spare = new ItemStack(ModItems.gun(PortalixVariant.BLUE));
  private final ItemStack previousSpareSlot;
  private final boolean noGravity;
  private final long start;
  private ItemEntity target;
  private BlockPos water;
  private long drying;

  GunWaterRegression(RegressionWorld world) {
    this.world = world;
    previousSpareSlot = world.player.getInventory().getItem(8);
    world.player.getInventory().setItem(8, spare);
    noGravity = world.player.isNoGravity();
    world.player.setNoGravity(true);
    GunShootingRegression.prepareWall(world);
    geometry();
    world.player.setItemSlot(EquipmentSlot.MAINHAND, gun);
    start = world.level.getGameTime();
  }

  private void geometry() {
    var pos = new BlockPos(155, 104, 155);
    var top = Vec3.atBottomCenterOf(pos);
    world.block(pos, Blocks.WATER.defaultBlockState());
    var source = world.level.getFluidState(pos);
    double height = source.getHeight(world.level, pos);
    var above = top.add(0, 3, 0);
    var bottom = top.subtract(0, 2, 0);
    var waterHit = BlockPortalPlacement.trace(world.player, above, above, bottom);
    check(waterHit.kind() == GunShotPayload.End.WATER, "Water source did not stop a downward shot");
    near(waterHit.hit().getLocation(), top.add(0, height, 0), 1e-6, "Source surface height");
    check(BlockPortalPlacement.inWater(world.level, top.add(0, height - .001, 0))
        && !BlockPortalPlacement.inWater(world.level, top.add(0, height + .001, 0)), "Muzzle waterline");

    world.block(pos, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 5));
    var flow = BlockPortalPlacement.trace(world.player, above, above, bottom);
    near(flow.hit().getLocation(), top.add(0, world.level.getFluidState(pos).getHeight(world.level, pos), 0),
        1e-6, "Flow surface height");
    world.block(pos, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
    var front = top.add(0, .7, -2);
    var back = top.add(0, .7, 2);
    world.block(pos.south(), Blocks.STONE.defaultBlockState());
    var upper = BlockPortalPlacement.trace(world.player, front.add(0, .5, 0), front, back);
    check(upper.kind() == GunShotPayload.End.WATER, "Wet half of a waterlogged slab");
    check(Math.abs(upper.hit().getLocation().z - pos.getZ()) < 1e-6, "Front of waterlogged block");
    check(BlockPortalPlacement.trace(world.player, front.add(0, -.5, 0), front.add(0, -.5, 0),
        back.add(0, -.5, 0)).kind() == GunShotPayload.End.BLOCK, "Solid half of a waterlogged slab");
    world.block(pos.north(), Blocks.STONE.defaultBlockState());
    var wall = BlockPortalPlacement.trace(world.player, front, front, back);
    check(wall.kind() == GunShotPayload.End.BLOCK && wall.hit().getBlockPos().equals(pos.north()),
        "Water behind a wall intercepted the shot");
  }

  private void aim(double x) {
    world.player.snapTo(x, 104 - world.player.getEyeHeight(), 152.5, 0, 0);
    world.player.setDeltaMovement(Vec3.ZERO);
    world.player.setOldPosAndRot();
  }

  private void command(GunCommand command) {
    PortalServerEvents.receiveGunCommand(world.player, command);
  }

  private <T> List<T> packets(Class<T> type) {
    world.channel.flushOutbound();
    world.channel.runPendingTasks();
    return world.channel.outboundMessages().stream()
        .filter(ClientboundCustomPayloadPacket.class::isInstance)
        .map(ClientboundCustomPayloadPacket.class::cast).map(ClientboundCustomPayloadPacket::payload)
        .filter(type::isInstance).map(type::cast).toList();
  }

  @Override
  public boolean tick() {
    long now = world.level.getGameTime();
    int age = Math.toIntExact(now - start);
    switch (age) {
      case 0 -> { aim(154.5); command(GunCommand.FIRE_BLUE); }
      case 4 -> { aim(163.5); command(GunCommand.FIRE_ORANGE); }
      case 8 -> {
        check(PortalTopology.links(world.level).stream().anyMatch(link -> link.gun().equals(PortalixIdentity.get(gun))),
            "Dry shots did not create a pair");
        world.block(new BlockPos(163, 103, 155), Blocks.WATER.defaultBlockState());
        command(GunCommand.FIRE_BLUE);
        check(packets(GunShotPayload.class).getLast().endKind() == GunShotPayload.End.WATER,
            "Shore shot did not terminate in water");
      }
      case 12 -> {
        check(PortalTopology.links(world.level).size() == 2, "Shooting into water cleared existing portals");
        aim(157.5);
        command(GunCommand.FIRE_BLUE);
        target = world.item(world.player.getEyePosition().add(0, 0, 1.5));
        command(GunCommand.TOGGLE_GRAB);
        check(CarryBindings.holderId(target) == world.player.getId(), "Missing initial grab");
        water = BlockPos.containing(GunMuzzle.position(world.player, PortalEyePose.sample(world.player)));
        world.block(water, Blocks.WATER.defaultBlockState());
      }
      case 13 -> {
        check(GunMoisture.dryingSince(gun) == GunMoisture.SUBMERGED, "Tick did not wet held gun");
        check(GunMoisture.dryingSince(spare) == GunMoisture.DRY, "Submersion affected a stowed dry gun");
        check(CarryBindings.holderId(target) == -1 && PortalTopology.links(world.level).isEmpty(),
            "Submersion did not clear grab and portals");
        check(packets(GunEventPayload.class).getLast().kind() == GunEventKind.WATER_RESET_WITH_RELEASE
            && packets(PortalOwnedStatePayload.class).getLast().state().effects() == Effects.NORMAL,
            "Submersion did not play the water reset");
        check(packets(PortalImpactPayload.class).size() == 2, "In-flight shot survived submersion");
      }
      case 16 -> {
        command(GunCommand.FIRE_BLUE);
        command(GunCommand.TOGGLE_GRAB);
        check(CarryBindings.holderId(target) == -1, "Wet gun grabbed a target");
        world.player.setItemSlot(EquipmentSlot.MAINHAND, spare);
        world.player.getInventory().setItem(8, gun);
        world.block(world.player.blockPosition(), Blocks.WATER.defaultBlockState());
      }
      case 17, 19 -> world.player.doTick();
      case 18 -> {
        check(GunMoisture.dryingSince(gun) == GunMoisture.SUBMERGED, "Stowed wet gun dried underwater");
        check(GunMoisture.dryingSince(spare) == GunMoisture.SUBMERGED, "Freshly equipped gun stayed dry");
        world.block(world.player.blockPosition(), Blocks.AIR.defaultBlockState());
        world.block(water, Blocks.AIR.defaultBlockState());
        aim(163.5);
      }
      case 20 -> {
        drying = GunMoisture.dryingSince(gun);
        check(drying >= start && drying <= now, "Stowed gun did not start drying on land: since=" + drying + ", inWater=" + world.player.isInWater());
        world.player.getInventory().setItem(8, spare);
        var ops = world.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var saved = ItemStack.CODEC.encodeStart(ops, gun).getOrThrow();
        var restored = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        check(GunMoisture.dryingSince(restored) == drying
            && PortalixIdentity.get(gun).equals(PortalixIdentity.get(restored)),
            "Item stack persistence lost the drying time or gun identity");
        world.player.setItemSlot(EquipmentSlot.MAINHAND, gun);
        command(GunCommand.FIRE_ORANGE);
        check(packets(GunShotPayload.class).size() == 4, "A wet trigger emitted a projectile");
        var events = packets(GunEventPayload.class).stream().map(GunEventPayload::kind).toList();
        int reset = events.lastIndexOf(GunEventKind.WATER_RESET_WITH_RELEASE);
        check(reset >= 0 && events.subList(reset + 1, events.size()).equals(
            List.of(GunEventKind.FIRE_BLUE, GunEventKind.FIRE_ORANGE)),
            "Wrong trigger responses during immersion and recovery: " + events);
        command(GunCommand.TOGGLE_GRAB);
        check(packets(GunEventPayload.class).getLast().kind() == GunEventKind.GRAB_FAILED
            && CarryBindings.holderId(target) == -1, "Drying gun did not reject the grab");
        water = BlockPos.containing(GunMuzzle.position(world.player, PortalEyePose.sample(world.player)));
        world.block(water, Blocks.WATER.defaultBlockState());
        command(GunCommand.SYNC_STATE);
        check(GunMoisture.dryingSince(gun) == drying, "State sync sampled gun moisture");
      }
      case 21 -> {
        check(GunMoisture.dryingSince(gun) == GunMoisture.SUBMERGED, "Reimmersion kept old drying deadline");
        world.block(water, Blocks.AIR.defaultBlockState());
      }
      case 22 -> {
        drying = GunMoisture.dryingSince(gun);
        check(drying >= now - 1 && drying <= now, "Drying did not resume after leaving water");
      }
    }
    if (age < 22) return false;
    long elapsed = now - drying;
    var state = GunMoisture.indicator(GunMoisture.dryingSince(gun), now);
    var expected = elapsed < 40 ? GunMoisture.Indicator.OFF
        : elapsed < 200 ? (elapsed % 20 < 10 ? GunMoisture.Indicator.RED : GunMoisture.Indicator.OFF)
        : GunMoisture.Indicator.GREEN;
    check(state == expected, "Wrong recovery light at tick " + elapsed + ": " + state);
    if (elapsed < 200) return false;
    command(GunCommand.FIRE_BLUE);
    check(GunMoisture.dryingSince(gun) == GunMoisture.DRY && packets(GunShotPayload.class).size() == 5,
        "First live shot failed to clear green at tick 200");
    check(GunMoisture.indicator(drying, now + 59) == GunMoisture.Indicator.GREEN
        && GunMoisture.indicator(drying, now + 60) == GunMoisture.Indicator.NORMAL, "Green expiry");
    return true;
  }

  @Override
  public void close() {
    command(GunCommand.RESET);
    world.player.getInventory().setItem(8, previousSpareSlot);
    world.player.setNoGravity(noGravity);
  }
}
