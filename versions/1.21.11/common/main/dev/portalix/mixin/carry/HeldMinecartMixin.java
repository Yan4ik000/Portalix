package dev.portalix.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.carry.CarryBindings;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.server.PortalServerEvents;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
abstract class HeldMinecartMixin extends MinecartBehavior {
  protected HeldMinecartMixin(AbstractMinecart cart) {
    super(cart);
  }

  @ModifyExpressionValue(method = {"tick", "moveAlongTrack"}, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
  private BlockState portalix$track(BlockState state) {
    if (!BaseRailBlock.isRail(state)) return state;
    if (CarryBindings.holderId(minecart) >= 0) return Blocks.AIR.defaultBlockState();
    if (!PortalServerEvents.inCarryFlight(minecart)) return state;

    // Vanilla also checks the block below the cart. Let a released cart fall to the track first.
    var track = EntityMotion.railPosition(minecart);
    var pos = minecart.getCurrentBlockPosOrRailBelow();
    double height = track != null ? track.y : pos.getY() + state.getShape(level(), pos).max(Direction.Axis.Y);
    return minecart.getY() > height ? Blocks.AIR.defaultBlockState() : state;
  }
}
