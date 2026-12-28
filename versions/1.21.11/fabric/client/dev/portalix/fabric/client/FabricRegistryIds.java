package dev.portalix.fabric.client;

import dev.portalix.network.PaperRegistries;
import net.fabricmc.fabric.impl.client.registry.sync.ClientRegistrySyncHandler;
import net.fabricmc.fabric.impl.registry.sync.RemapException;
import net.fabricmc.fabric.impl.registry.sync.packet.RegistrySyncPayload;
import net.minecraft.resources.ResourceKey;

final class FabricRegistryIds {
  private FabricRegistryIds() {}

  static void apply(PaperRegistries payload) throws RemapException {
    var mappings = FabricPaperProtocol.mappings(payload, ResourceKey::identifier);
    ClientRegistrySyncHandler.apply(new RegistrySyncPayload(mappings));
  }
}
