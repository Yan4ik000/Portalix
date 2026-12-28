package dev.portalix.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.carry.CarryBindings;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.server.PortalServerEvents;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractMinecart.class)
abstract class HeldMinecartMixin {
  @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/block/BaseRailBlock;isRail(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
  private boolean portalix$onRails(boolean onRails) {
    if (!onRails) return false;
    var cart = (AbstractMinecart) (Object) this;
    if (CarryBindings.holderId(cart) >= 0) return false;
    if (!PortalServerEvents.inCarryFlight(cart)) return true;
    var track = EntityMotion.railPosition(cart);
    return track == null || cart.getY() <= track.y;
  }
}
