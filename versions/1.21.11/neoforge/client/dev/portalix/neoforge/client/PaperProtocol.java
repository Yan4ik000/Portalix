package dev.portalix.neoforge.client;

import dev.portalix.PortalixMod;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.PaperRegistries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = PortalixMod.MOD_ID, value = Dist.CLIENT)
final class PaperProtocol {
  private PaperProtocol() {}

  @SubscribeEvent
  static void register(RegisterPayloadHandlersEvent event) {
    var registrar = event.registrar(Integer.toString(ModNetworking.PROTOCOL_VERSION)).optional();
    registrar.configurationToClient(PaperRegistries.TYPE, PaperRegistries.CODEC);
    registrar.configurationToServer(PaperRegistries.REPLY, PaperRegistries.REPLY_CODEC,
        (payload, context) -> context.disconnect(PaperRegistries.incompatibleMessage()));
  }

  @SubscribeEvent
  static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
    event.register(PaperRegistries.TYPE, PaperConfiguration::configure);
  }
}
