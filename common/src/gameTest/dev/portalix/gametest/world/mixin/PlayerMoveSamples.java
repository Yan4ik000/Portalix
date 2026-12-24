package dev.portalix.gametest.world.mixin;

import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.world.CrossingAck;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.portalix.client.portal.PlayerPortalMoves", remap = false)
abstract class PlayerMoveSamples {
  @Inject(method = "predicted", at = @At("RETURN"))
  private void prediction(long sequence, List<PortalLink> crossings, CallbackInfo ci) {
    CrossingAck.predicted(sequence, crossings);
  }

  @Inject(method = "acknowledged", at = @At("RETURN"))
  private void response(long sequence, boolean accepted, List<PortalLink> actual,
                        CallbackInfoReturnable<List<PortalLink>> result) {
    CrossingAck.acknowledged(sequence, accepted, actual, result.getReturnValue());
  }
}
