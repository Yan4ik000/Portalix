package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.neoforge.client.PaperConfiguration;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientConfigurationPacketListenerImpl.class)
abstract class PaperConnectionInitMixin {
  @Shadow(remap = false) private boolean initializedConnection;

  // Older NeoForge versions reset the channel setup at configuration finish
  // if the replacement listener has not seen a brand packet.
  @Inject(method = "<init>", at = @At("RETURN"))
  private void portalix$resumeConnection(CallbackInfo ci) {
    var listener = (ClientConfigurationPacketListenerImpl) (Object) this;
    if (PaperConfiguration.verified(listener.getConnection())) initializedConnection = true;
  }

  // Both packets start on Netty. NeoForge sets this flag before vanilla queues
  // the brand for replay on the client thread. Only the first packet may install
  // the connection filters, but the replay must still reach the vanilla handler.
  @ModifyExpressionValue(method = {
      "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V",
      "handleEnabledFeatures"
  }, at = @At(value = "INVOKE", remap = false,
      target = "Lnet/neoforged/neoforge/network/connection/ConnectionType;isOther()Z"), require = 2)
  private boolean portalix$needsInitialization(boolean other) {
    return other && !initializedConnection;
  }
}
