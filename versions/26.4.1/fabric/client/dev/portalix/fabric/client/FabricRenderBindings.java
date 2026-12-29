package dev.portalix.fabric.client;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockRenderer;
import dev.portalix.client.gun.render.GunRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderers;

final class FabricRenderBindings {
  private FabricRenderBindings() {}

  static void registerCarriedBlock() {
    EntityRenderers.register(
        BuiltInClientRegistries.ENTITY_RENDERER, CarriedBlock.TYPE.get(), CarriedBlockRenderer::new);
  }

  static void registerMaterialsAndHud() {
    HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> new HudElement() {
      @Override
      public void update(DeltaTracker delta) {
        original.update(delta);
      }

      @Override
      public void extractRenderState(GuiGraphicsExtractor graphics) {
        original.extractRenderState(graphics);
        GunRenderEvents.renderCrosshair(graphics);
      }
    });
  }
}
