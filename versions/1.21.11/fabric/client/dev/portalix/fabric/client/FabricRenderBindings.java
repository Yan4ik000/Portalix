package dev.portalix.fabric.client;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

final class FabricRenderBindings {
  private FabricRenderBindings() {}

  static void registerCarriedBlock() {
    EntityRendererRegistry.register(CarriedBlock.TYPE.get(), CarriedBlockRenderer::new);
  }
}
