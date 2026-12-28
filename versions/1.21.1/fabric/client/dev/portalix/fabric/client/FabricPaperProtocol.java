package dev.portalix.fabric.client;

import dev.portalix.fabric.FabricProtocol;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.PaperRegistries;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.impl.registry.sync.RemapException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;

final class FabricPaperProtocol {
  private FabricPaperProtocol() {}

  static void configure(PaperRegistries payload, ClientConfigurationNetworking.Context context,
      Function<RemapException, Component> reason) {
    if (!payload.compatible()) {
      context.responseSender().disconnect(FabricProtocol.incompatibleMessage());
      return;
    }
    try {
      FabricRegistryIds.apply(payload);
    } catch (RemapException exception) {
      var message = reason.apply(exception);
      context.responseSender().disconnect(message != null ? message : FabricProtocol.incompatibleMessage());
      return;
    }
    FabricProtocolVerification.mark(context, true);
    context.responseSender().sendPacket(new PaperRegistries.Reply(ModNetworking.PROTOCOL_VERSION));
  }

  static <I> Map<I, Object2IntMap<I>> mappings(PaperRegistries payload, Function<ResourceKey<?>, I> identifier) {
    Map<I, Object2IntMap<I>> mappings = new HashMap<>();
    for (int i = 0; i < PaperRegistries.REGISTRIES.size(); i++) {
      var keys = payload.entries().get(i);
      var ids = new Object2IntOpenHashMap<I>(keys.size());
      for (int id = 0; id < keys.size(); id++) ids.put(identifier.apply(keys.get(id)), id);
      mappings.put(identifier.apply(PaperRegistries.REGISTRIES.get(i).key()), ids);
    }
    return mappings;
  }
}
