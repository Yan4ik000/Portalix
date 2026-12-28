package dev.portalix.fabric.client;

import dev.portalix.network.PaperRegistries;
import net.fabricmc.fabric.impl.registry.sync.RegistrySyncManager;
import net.fabricmc.fabric.impl.registry.sync.RemapException;
import net.fabricmc.fabric.impl.registry.sync.RemappableRegistry;
import net.minecraft.resources.ResourceKey;

final class FabricRegistryIds {
  private FabricRegistryIds() {}

  static void apply(PaperRegistries payload) throws RemapException {
    var mappings = FabricPaperProtocol.mappings(payload, ResourceKey::location);
    RegistrySyncManager.apply(mappings, RemappableRegistry.RemapMode.REMOTE);
  }
}
