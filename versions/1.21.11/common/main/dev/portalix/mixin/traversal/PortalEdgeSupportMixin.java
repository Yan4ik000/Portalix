package dev.portalix.mixin.traversal;

import dev.portalix.portal.traversal.PortalCollisionWorld;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PortalEdgeSupportMixin {
  @Inject(method = "canFallAtLeast", at = @At("HEAD"), cancellable = true)
  private void portalix$support(
      double x, double z, double depth, CallbackInfoReturnable<Boolean> callback) {
    Boolean result = PortalCollisionWorld.canFallAtLeast((Player) (Object) this, x, z, depth);
    if (result != null) callback.setReturnValue(result);
  }
}
