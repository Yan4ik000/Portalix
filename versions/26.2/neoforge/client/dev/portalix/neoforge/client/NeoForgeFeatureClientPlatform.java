package dev.portalix.neoforge.client;

import dev.portalix.client.gun.model.GunMeshFeatureRenderer;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.render.LinearParticleRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.neoforged.neoforge.client.event.RegisterFeatureRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.submit.RenderPhaseKeys;
import net.neoforged.neoforge.common.NeoForge;

abstract class NeoForgeFeatureClientPlatform extends NeoForgeClientEvents {
  private void registerFeatures() {
    NeoForge.EVENT_BUS.addListener((RegisterFeatureRenderersEvent event) -> {
      event.register(GunMeshFeatureRenderer.TYPE, new GunMeshFeatureRenderer());
      event.register(PortalSurfaceRenderer.TYPE, new PortalSurfaceRenderer());
      event.register(LinearParticleRenderer.TYPE, new LinearParticleRenderer());
    });
  }

  @Override
  public void submit(OrderedSubmitNodeCollector collector, Phase phase, SubmitNode node) {
    collector.submitSpecial(switch (phase) {
      case SOLID -> RenderPhaseKeys.SOLID;
      case AFTER_TERRAIN -> RenderPhaseKeys.AFTER_TERRAIN;
      case TRANSLUCENT_CUSTOM_GEOMETRY -> RenderPhaseKeys.TRANSLUCENT_CUSTOM_GEOMETRY;
    }, node);
  }

  @Override
  public void registerRenderEvents() {
    eventBus().addListener((RegisterRenderPipelinesEvent event) ->
        ClientPlatform.registerPipelines(event::registerPipeline));
    registerFeatures();
    NeoForge.EVENT_BUS.addListener((SubmitCustomGeometryEvent event) ->
        GunRenderEvents.collect(event.getSubmitNodeCollector(), event.getLevelRenderState()));
    NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Post event) -> {
      if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
          && !Minecraft.getInstance().gui.hud.isHidden())
        GunRenderEvents.renderCrosshair(event.getGuiGraphics());
    });
  }
}
