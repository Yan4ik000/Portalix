package dev.portalix.paper.mixin.network;

import dev.portalix.paper.network.PaperConnection;
import dev.portalix.paper.network.PaperHandshake;
import dev.portalix.paper.network.PaperNetworking;
import dev.portalix.paper.network.PaperPayloads;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonPacketListenerMixin {
  @Shadow @Final protected MinecraftServer server;

  @Inject(method = "handlePong", at = @At("HEAD"), cancellable = true)
  private void portalix$onPong(ServerboundPongPacket packet, CallbackInfo ci) {
    if (packet.getId() != PaperHandshake.PING
        || !((Object) this instanceof ServerConfigurationPacketListenerImpl config)) return;
    PaperPayloads.ensureServerThread(packet, config, server);
    ((PaperConnection) config.connection).portalix$handshake().onPong(config);
    ci.cancel();
  }

  @Inject(method = "handleCustomPayload", cancellable = true, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER))
  private void portalix$receive(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
    if (!(packet.payload() instanceof DiscardedPayload payload)) return;
    if ((Object) this instanceof ServerConfigurationPacketListenerImpl config) {
      if (((PaperConnection) config.connection).portalix$handshake().receive(config, payload)) ci.cancel();
    } else if ((Object) this instanceof ServerGamePacketListenerImpl game) {
      if (PaperNetworking.receive(game.player, payload)) ci.cancel();
    }
  }
}
