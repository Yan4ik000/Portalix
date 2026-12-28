package dev.portalix.fabric.client;

import dev.portalix.PortalixMod;
import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.PortalixUpdateChecker;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.fabric.FabricProtocol;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.gun.GunCommandPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

public final class PortalixFabricClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    FabricLoader loader = FabricLoader.getInstance();
    PortalixClientSettings.load(loader.getConfigDir());
    String version = loader.getModContainer(PortalixMod.MOD_ID).orElseThrow()
        .getMetadata().getVersion().getFriendlyString();
    registerProtocolCheck();
    FabricClientPlatform.registerRenderers();
    ClientNetworking.register(new FabricClientNetworking());
    PortalixClient.register();
    PortalixClient.initialize();
    ClientTickEvents.END_CLIENT_TICK.register(PortalixClient::tick);
    ClientPlayConnectionEvents.JOIN.register((listener, sender, client) ->
        PortalixUpdateChecker.check(client, listener.getConnection(), "fabric", version));
    ClientPlayConnectionEvents.DISCONNECT.register(
        (handler, client) -> PortalixClient.disconnected(client.player));
  }

  private static void registerProtocolCheck() {
    ClientConfigurationNetworking.registerGlobalReceiver(FabricProtocol.TYPE, (payload, context) -> {
      FabricProtocolVerification.mark(context, payload.version() == ModNetworking.PROTOCOL_VERSION);
      context.responseSender().sendPacket(new FabricProtocol(ModNetworking.PROTOCOL_VERSION));
    });
    ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
      // Older Portalix servers advertise the play channel without a version check.
      if (!FabricProtocolVerification.verified(listener)
          && ClientPlayNetworking.canSend(GunCommandPayload.TYPE)) {
        listener.getConnection().disconnect(FabricProtocol.incompatibleMessage());
      }
    });
  }
}
