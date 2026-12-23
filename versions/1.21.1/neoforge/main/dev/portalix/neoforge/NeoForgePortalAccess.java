package dev.portalix.neoforge;

import dev.portalix.mixin.traversal.EntityAccessor;
import dev.portalix.neoforge.mixin.NeoForgeFluidHeightAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.neoforge.event.level.BlockEvent;

final class NeoForgePortalAccess {
  private NeoForgePortalAccess() {}

  static boolean beforeBlockBreak(
      ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
  }

  static boolean refreshPlayerFluids(ServerPlayer player) {
    boolean eyesWereInWater = player.getEyeInFluidType() == NeoForgeMod.WATER_TYPE.value();
    var access = (EntityAccessor) player;
    access.portalix$updateFluidOnEyes();
    access.portalix$wasEyeInWater(eyesWereInWater);
    ((NeoForgeFluidHeightAccessor) player).portalix$fluidTypeHeights().clear();
    if (player.getVehicle() instanceof Boat boat && !boat.isUnderWater()) return false;
    // Here NeoForge combines all fluid heights and forces. Base tick owns the impulse.
    var velocity = player.getDeltaMovement();
    player.updateFluidHeightAndDoFluidPushing();
    player.setDeltaMovement(velocity);
    return player.isInFluidType(NeoForgeMod.WATER_TYPE.value());
  }
}
