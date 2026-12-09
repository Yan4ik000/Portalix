package dev.portalix.fabric;

import dev.portalix.mixin.traversal.EntityAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

final class FabricPlayerFluidAccess {
  private FabricPlayerFluidAccess() {}

  static boolean refreshPlayerFluids(ServerPlayer player) {
    var access = (EntityAccessor) player;
    access.portalix$updateFluidOnEyes();
    player.updateFluidHeightAndDoFluidPushing(FluidTags.LAVA, 0);
    boolean touchingWater = player.updateFluidHeightAndDoFluidPushing(FluidTags.WATER, 0);
    return touchingWater && !(player.getVehicle() instanceof AbstractBoat boat && !boat.isUnderWater());
  }
}
