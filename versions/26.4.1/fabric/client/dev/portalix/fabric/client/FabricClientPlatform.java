package dev.portalix.fabric.client;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class FabricClientPlatform extends FabricFeatureClientPlatform {
  @Override
  public void registerKeyMapping(KeyMapping mapping) {
    KeyMappingHelper.registerKeyMapping(mapping, KeyMappingContext.IN_GAME);
  }
}
