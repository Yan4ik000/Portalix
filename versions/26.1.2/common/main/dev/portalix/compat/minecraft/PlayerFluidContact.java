package dev.portalix.compat.minecraft;

import dev.portalix.mixin.traversal.EntityAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;

public final class PlayerFluidContact {
  private PlayerFluidContact() {}

  public static boolean refresh(ServerPlayer player) {
    var access = (EntityAccessor) player;
    access.portalix$wasEyeInWater(player.isEyeInFluid(FluidTags.WATER));
    var fluids = access.portalix$fluidInteraction();
    fluids.update(player, true);
    return fluids.isInFluid(FluidTags.WATER);
  }
}
