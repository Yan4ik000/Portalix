package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.neoforge.NeoForgeNetworking;
import dev.portalix.neoforge.client.PaperConfiguration;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NetworkRegistry.class, remap = false)
abstract class PaperChannelsMixin {
  @ModifyExpressionValue(method = "onCommonRegister", at = @At(value = "INVOKE",
      target = "Lnet/neoforged/neoforge/network/registration/NetworkRegistry;getCommonPlayChannels("
          + "Lnet/minecraft/network/protocol/PacketFlow;)Ljava/util/Set;"))
  private static Set<?> portalix$advertiseReceivers(Set<?> optional,
      @Local(argsOnly = true) ICommonPacketListener listener) {
    if (!(listener instanceof ClientConfigurationPacketListener)
        || !PaperConfiguration.advertised(listener.getConnection())) return optional;
    return Stream.concat(optional.stream(), NeoForgeNetworking.clientboundChannels().stream())
        .collect(Collectors.toSet());
  }
}
