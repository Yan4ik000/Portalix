package dev.portalix.mixin.traversal;

import dev.portalix.server.portal.PlayerPortalMoveState;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class PortalMovementClockMixin {
  @Shadow @Final protected MinecraftServer server;
  @Shadow private boolean keepAlivePending;
  @Shadow private long keepAliveChallenge;
  @Shadow private long keepAliveTime;

  @Inject(method = "handleKeepAlive", at = @At("HEAD"))
  private void portalix$acknowledgeKeepAliveClock(ServerboundKeepAlivePacket packet, CallbackInfo ci) {
    if (!keepAlivePending || packet.getId() != keepAliveChallenge
        || !((Object) this instanceof ServerGamePacketListenerImpl listener)) return;
    long sentAt = keepAliveTime;
    // Keep vanilla's Netty liveness check, but queue the clock behind prior movement packets.
    server.execute(() -> PlayerPortalMoveState.of(listener.player).acknowledgeKeepAlive(sentAt));
  }

  @Inject(method = "handlePong", at = @At("HEAD"))
  private void portalix$acknowledgeOrderedPong(ServerboundPongPacket packet, CallbackInfo ci) {
    if (!((Object) this instanceof ServerGamePacketListenerImpl listener)) return;
    PacketUtils.ensureRunningOnSameThread(packet, listener, server);
    int id = packet.getId();
    if (id < 0) PlayerPortalMoveState.of(listener.player).acknowledgeClock(id);
    else if (id > 0) ((ChunkDeliveryAccess) listener.chunkSender).portalix$confirmRefresh(listener.player, id);
  }
}
