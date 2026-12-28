package dev.portalix.paper.mixin.network;

import dev.portalix.paper.network.PaperNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ClientboundCustomPayloadPacket.class)
abstract class ClientboundCustomPayloadPacketMixin {
  // Bundled movement and entity tracking packets also carry Portalix payloads.
  @ModifyArg(method = "<clinit>", index = 0, at = @At(value = "INVOKE", ordinal = 0,
      target = "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec("
          + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;"
          + "Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"))
  private static CustomPacketPayload.FallbackProvider<RegistryFriendlyByteBuf> portalix$gameplayCodecs(
      CustomPacketPayload.FallbackProvider<RegistryFriendlyByteBuf> original) {
    return PaperNetworking.fallback(original);
  }
}
