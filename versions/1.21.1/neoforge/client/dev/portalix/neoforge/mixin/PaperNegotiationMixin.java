package dev.portalix.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.neoforge.client.PaperConfiguration;
import java.util.List;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.neoforged.neoforge.network.negotiation.NegotiableNetworkComponent;
import net.neoforged.neoforge.network.negotiation.NegotiationResult;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NetworkRegistry.class, remap = false)
abstract class PaperNegotiationMixin {
  @WrapOperation(method = "initializeOtherConnection(Lnet/minecraft/network/protocol/configuration/ClientConfigurationPacketListener;)V",
      at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/network/negotiation/NetworkComponentNegotiator;"
          + "negotiate(Ljava/util/List;Ljava/util/List;)Lnet/neoforged/neoforge/network/negotiation/NegotiationResult;"))
  private static NegotiationResult portalix$checkClient(List<NegotiableNetworkComponent> server,
      List<NegotiableNetworkComponent> client, Operation<NegotiationResult> original,
      @Local(argsOnly = true) ClientConfigurationPacketListener listener) {
    return original.call(server, PaperConfiguration.checkNow(listener.getConnection(), client));
  }
}
