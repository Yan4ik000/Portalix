package dev.portalix.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.portalix.fabric.client.FabricClientNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class FabricBundledPayloadMixin {
  // Fabric 1.21.1 calls Minecraft.execute even inside a main-thread bundle.
  // The reentrant executor then runs a crossing after the vanilla deltas it precedes.
  @WrapWithCondition(method = "handleBundlePacket", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
  private boolean portalix$receiveInOrder(Packet<?> packet, PacketListener listener) {
    if (!(packet instanceof ClientboundCustomPayloadPacket custom)) return true;
    var client = Minecraft.getInstance();
    return !client.isSameThread() || !FabricClientNetworking.receiveInline(custom.payload(), client);
  }
}
