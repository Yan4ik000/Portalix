package dev.portalix.gametest.gun;

import com.mojang.blaze3d.platform.InputConstants;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryBindings;
import dev.portalix.client.PortalixClient;
import dev.portalix.gametest.Course;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.network.gun.GunCommand;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class DedicatedInteraction {
  private static final BlockPos SOURCE = new BlockPos(0, 65, -2);
  private static final BlockPos LAMP = SOURCE.east();

  private DedicatedInteraction() {}

  static void carry(Course c, GunProbe probe, UUID gun) {
    c.label("Gun received from the server");
    probe.hideHud = true;
    try {
      click(c, "key.keyboard.3");
      c.await("Empty hand", 80, () -> c.readClient(mc ->
          mc.player.getMainHandItem().isEmpty() && PortalixClient.displayedGun().isEmpty()));
      var empty = c.frame();
      draw(c, gun);
      var hand = c.frame();
      GunPixels.model(c, "first-person", empty, hand, GunPixels.hand(hand));
    } finally {
      probe.hideHud = false;
    }

    c.label("Power the lamp with a carried block");
    c.aim(Vec3.atCenterOf(SOURCE), 16);
    c.await("Redstone block powers the lamp", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(SOURCE).is(Blocks.REDSTONE_BLOCK) && mc.level.getBlockState(LAMP).is(Blocks.REDSTONE_LAMP)
            && mc.level.getBlockState(LAMP).getValue(BlockStateProperties.LIT)));
    c.command(GunCommand.TOGGLE_GRAB);
    // Only the server updates the lamp. The carried entity and its client prediction are not enough.
    c.await("Lifting the block turns the lamp off", 80, () -> c.readClient(mc -> {
      int id = CarryBindings.heldEntityId(mc.level, mc.player.getId());
      return mc.level.getEntity(id) instanceof CarriedBlock block && block.origin().equals(SOURCE)
          && block.state().is(Blocks.REDSTONE_BLOCK) && mc.level.getBlockState(SOURCE).isAir()
          && !mc.level.getBlockState(LAMP).getValue(BlockStateProperties.LIT);
    }));
    int id = c.readClient(mc -> CarryBindings.heldEntityId(mc.level, mc.player.getId()));
    c.look(125, -10, 12);
    c.await("Redstone block follows the gun", 60, () -> c.readClient(mc ->
        mc.level.getEntity(id) instanceof CarriedBlock block && block.getX() < -1));
    c.await("Held redstone block visible", 60, () -> GunPixels.redstoneBlock(c.frame()));
    c.photo("held");
    c.aim(Vec3.atCenterOf(SOURCE), 12);
    c.await("Block aligned with its original cell", 60, () -> c.readClient(mc ->
        mc.level.getEntity(id) instanceof CarriedBlock block
            && block.getBoundingBox().getCenter().distanceToSqr(Vec3.atCenterOf(SOURCE)) < .04));
    c.command(GunCommand.FIRE_ORANGE);
    c.await("Returned block powers the lamp again", 80, () -> c.readClient(mc ->
        CarryBindings.heldEntityId(mc.level, mc.player.getId()) == -1 && mc.level.getEntity(id) == null
            && mc.level.getBlockState(SOURCE).is(Blocks.REDSTONE_BLOCK)
            && mc.level.getBlockState(LAMP).getValue(BlockStateProperties.LIT)));
    c.await("Restored redstone block visible", 60, () -> GunPixels.redstoneBlock(c.frame()));
    c.photo("restored");
  }

  static void projectile(Course c, UUID gun) {
    c.label("Snowball through the orange portal");
    click(c, "key.keyboard.2");
    c.await("Snowball in hand", 80, () -> c.readClient(mc ->
        mc.player.getMainHandItem().is(Items.SNOWBALL) && PortalixClient.displayedGun().isEmpty()));
    c.aim(new Vec3(2.5, 65.25, 8), 8);
    click(c, "key.mouse.right");
    var lane = new AABB(-5, 64, 0, 5, 67, 8);
    c.await("Snowball approaching the orange portal", 40, () -> c.readClient(mc ->
        !mc.level.getEntities(mc.player, lane, e -> snowball(e) && e.getX() > .5).isEmpty()));
    c.await("Snowball emerged at the blue portal", 40, () -> c.readClient(mc ->
        !mc.level.getEntities(mc.player, lane, e -> snowball(e) && e.getX() < -1).isEmpty()));
    c.await("Server confirmed impact beyond the exit", 40, () -> c.readClient(mc -> {
      for (var pos : BlockPos.betweenClosed(-5, 63, 1, -2, 63, 6)) {
        var state = mc.level.getBlockState(pos);
        if (state.is(Blocks.TARGET) && state.getValue(BlockStateProperties.POWER) > 0) return true;
      }
      return false;
    }));
    draw(c, gun);
  }

  private static boolean snowball(Entity entity) {
    return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals("minecraft:snowball");
  }

  private static void draw(Course c, UUID gun) {
    click(c, "key.keyboard.1");
    c.await("Original gun drawn", 80, () -> c.readClient(mc ->
        gun.equals(PortalGunIdentity.get(PortalixClient.displayedGun()))
            && !PortalixClient.localAnimation().isHolstering() && !PortalixClient.localAnimation().isDrawing()));
  }

  private static void click(Course c, String key) {
    c.client(mc -> KeyMapping.click(InputConstants.getKey(key)));
  }
}
