package dev.portalix.mixin.traversal;

import dev.portalix.compat.minecraft.OrderedKeepAlive;
import dev.portalix.server.portal.PlayerPortalMoveState;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class PortalMovementClockMixin {
  @Shadow @Final protected MinecraftServer server;

  // Both servers use the send time in milliseconds as the challenge and update latency only on a match.
  @Inject(method = "handleKeepAlive", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
      target = "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;latency:I"), require = 1, allow = 1)
  private void portalix$acknowledgeKeepAliveClock(ServerboundKeepAlivePacket packet, CallbackInfo ci) {
    if (!((Object) this instanceof ServerGamePacketListenerImpl listener)) return;
    OrderedKeepAlive.acknowledge(server, listener, packet.getId());
  }

  @Inject(method = "handlePong", at = @At("HEAD"))
  private void portalix$acknowledgeOrderedPong(ServerboundPongPacket packet, CallbackInfo ci) {
    if (!((Object) this instanceof ServerGamePacketListenerImpl listener)) return;
    PacketUtils.ensureRunningOnSameThread(packet, listener, server.packetProcessor());
    int id = packet.getId();
    if (id < 0) PlayerPortalMoveState.of(listener.player).acknowledgeClock(id);
    else if (id > 0) ((ChunkDeliveryAccess) listener.chunkSender).portalix$confirmRefresh(listener.player, id);
  }
}
