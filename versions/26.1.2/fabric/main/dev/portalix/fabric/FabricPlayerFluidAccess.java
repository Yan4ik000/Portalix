package dev.portalix.fabric;

import dev.portalix.mixin.traversal.EntityAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;

final class FabricPlayerFluidAccess {
  private FabricPlayerFluidAccess() {}

  static boolean refreshPlayerFluids(ServerPlayer player) {
    var access = (EntityAccessor) player;
    access.portalix$wasEyeInWater(player.isEyeInFluid(FluidTags.WATER));
    var fluids = access.portalix$fluidInteraction();
    fluids.update(player, true);
    return fluids.isInFluid(FluidTags.WATER);
  }
}
