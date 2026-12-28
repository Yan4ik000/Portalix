package dev.portalix.fabric.client;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockRenderer;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.RenderPipelines;

final class FabricRenderBindings {
  private FabricRenderBindings() {}

  static void registerCarriedBlock() {
    EntityRendererRegistry.register(CarriedBlock.TYPE.get(), CarriedBlockRenderer::new);
  }

  static void registerMaterialsAndHud() {
    ClientPlatform.registerPipelines(RenderPipelines::register);
    HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original ->
        (graphics, delta) -> {
          original.extractRenderState(graphics, delta);
          GunRenderEvents.renderCrosshair(graphics);
        });
  }
}
