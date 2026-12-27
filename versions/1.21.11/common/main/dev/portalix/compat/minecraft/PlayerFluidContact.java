package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

public final class PlayerFluidContact {
  private PlayerFluidContact() {}

  public static boolean refresh(ServerPlayer player) {
    var access = (EntityAccessor) player;
    access.portalix$updateFluidOnEyes();
    player.updateFluidHeightAndDoFluidPushing(FluidTags.LAVA, 0);
    boolean touchingWater = player.updateFluidHeightAndDoFluidPushing(FluidTags.WATER, 0);
    return touchingWater && !(player.getVehicle() instanceof AbstractBoat boat && !boat.isUnderWater());
  }
}
