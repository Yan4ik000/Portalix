package dev.portalix.neoforge.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

public final class NeoForgeClientPlatform extends NeoForgeClientEvents {
  @Override
  public void registerRenderEvents() {
    eventBus().addListener((RegisterRenderPipelinesEvent event) ->
        ClientPlatform.registerPipelines(event::registerPipeline));
    NeoForge.EVENT_BUS.addListener((SubmitCustomGeometryEvent event) ->
        GunRenderEvents.collect(event.getSubmitNodeCollector(), event.getLevelRenderState()));
    NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Post event) -> {
      if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
          && !Minecraft.getInstance().options.hideGui)
        GunRenderEvents.renderCrosshair(event.getGuiGraphics());
    });
  }

  @Override
  public RenderPipeline pipeline(PipelineVariant variant) {
    return new NeoForgePipeline(variant);
  }

  private static final class NeoForgePipeline extends RenderPipeline {
    NeoForgePipeline(PipelineVariant variant) {
      super(
          variant.location(),
          variant.vertexShader(),
          variant.fragmentShader(),
          variant.defines(),
          variant.source().getSamplers(),
          variant.uniforms(),
          variant.source().getColorTargetState(),
          variant.source().getDepthStencilState(),
          variant.source().getPolygonMode(),
          variant.source().isCull(),
          variant.format(),
          variant.mode(),
          variant.source().getSortKey(),
          variant.source().getStencilTest());
    }
  }
}
