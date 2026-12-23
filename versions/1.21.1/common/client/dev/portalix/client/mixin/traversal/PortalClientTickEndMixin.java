package dev.portalix.client.mixin.traversal;

import dev.portalix.client.ClientNetworking;
import dev.portalix.network.portal.PortalClientTickEndPayload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class PortalClientTickEndMixin {
  @Inject(method = "tick", at = @At("TAIL"))
  private void portalix$endClientTick(CallbackInfo ci) {
    var client = (Minecraft) (Object) this;
    if (client.player != null && client.level != null && !client.isPaused()
        && ClientNetworking.canServerReceive(PortalClientTickEndPayload.TYPE))
      ClientNetworking.sendToServer(PortalClientTickEndPayload.INSTANCE);
  }
}
