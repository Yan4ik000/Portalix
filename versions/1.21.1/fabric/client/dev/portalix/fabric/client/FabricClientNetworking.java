package dev.portalix.fabric.client;

import dev.portalix.client.ClientNetworking;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class FabricClientNetworking implements ClientNetworking.Registration {
  private static final Map<CustomPacketPayload.Type<?>, BiConsumer<?, Minecraft>> PLAY = new HashMap<>();

  public FabricClientNetworking() {
    FabricProtocolVerification.registerPaper();
  }

  @Override
  public <T extends CustomPacketPayload> void register(
      CustomPacketPayload.Type<T> type, BiConsumer<T, Minecraft> receiver) {
    PLAY.put(type, receiver);
    ClientPlayNetworking.registerGlobalReceiver(type,
        (payload, context) -> receiver.accept(payload, context.client()));
  }

  @SuppressWarnings("unchecked")
  public static <T extends CustomPacketPayload> boolean receiveInline(T payload, Minecraft client) {
    var receiver = (BiConsumer<T, Minecraft>) PLAY.get(payload.type());
    if (receiver == null) return false;
    receiver.accept(payload, client);
    return true;
  }
}
