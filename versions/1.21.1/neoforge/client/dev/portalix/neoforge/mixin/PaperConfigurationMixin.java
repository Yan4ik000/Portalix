package dev.portalix.neoforge.mixin;

import dev.portalix.neoforge.client.PaperConfiguration;
import dev.portalix.network.PaperRegistries;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.neoforged.neoforge.registries.RegistryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientConfigurationPacketListenerImpl.class)
abstract class PaperConfigurationMixin {
  // NeoForge restores its frozen IDs on disconnect only once a play listener exists.
  @Inject(method = "onDisconnect", at = @At("HEAD"))
  private void portalix$restoreRegistries(DisconnectionDetails details, CallbackInfo ci) {
    var listener = (ClientConfigurationPacketListenerImpl) (Object) this;
    if (PaperConfiguration.verified(listener.getConnection())) RegistryManager.revertToFrozen();
  }

  @Inject(method = "handleConfigurationFinished", cancellable = true, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER))
  private void portalix$checkChannels(ClientboundFinishConfigurationPacket packet, CallbackInfo ci) {
    var listener = (ClientConfigurationPacketListenerImpl) (Object) this;
    if (listener.getConnectionType().isOther() && !listener.getConnection().isMemoryConnection()
        && !PaperConfiguration.verified(listener.getConnection())) {
      listener.disconnect(PaperRegistries.incompatibleMessage());
      ci.cancel();
    }
  }
}
