package dev.portalix.neoforge.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import java.util.Queue;
import neoforge.fun.qu_an.minecraft.asyncparticles.client.addon.GpuParticleGroup;
import neoforge.fun.qu_an.minecraft.asyncparticles.client.config.ConfigHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.blaze3d.validation.ValidationGpuTexture;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class NeoForgeClientPlatform implements ClientPlatform {
  @Override
  public void registerReloadListener(Identifier id, PreparableReloadListener listener) {
    eventBus().addListener((AddClientReloadListenersEvent event) -> {
          event.addListener(id, listener);
          event.addDependency(VanillaClientListeners.TEXTURES, id);
          event.addDependency(VanillaClientListeners.SHADERS, id);
        });
  }

  @Override
  public KeyMapping.Category registerKeyCategory(Identifier id) {
    var category = new KeyMapping.Category(id);
    eventBus().addListener((RegisterKeyMappingsEvent event) -> event.registerCategory(category));
    return category;
  }

  @Override
  public void registerKeyMapping(KeyMapping mapping) {
    eventBus().addListener((RegisterKeyMappingsEvent event) -> event.register(mapping));
  }

  @Override
  public boolean canServerReceive(CustomPacketPayload.Type<?> type) {
    var connection = Minecraft.getInstance().getConnection();
    return connection != null && connection.hasChannel(type);
  }

  private static IEventBus eventBus() {
    return ModList.get().getModContainerById(PortalixMod.MOD_ID).orElseThrow().getEventBus();
  }

  @Override
  public void registerRenderEvents() {
    eventBus().addListener((RegisterRenderPipelinesEvent event) ->
        ClientPlatform.registerPipelines(event::registerPipeline));
    NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Post event) -> {
      if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
          && !Minecraft.getInstance().options.hideGui)
        GunRenderEvents.renderCrosshair(event.getGuiGraphics());
    });
  }

  @Override
  public int openGlTextureId(GpuTexture texture) {
    return ClientPlatform.super.openGlTextureId(
        texture instanceof ValidationGpuTexture validated ? validated.getRealTexture() : texture);
  }

  @Override
  public boolean hasCustomOutline(Entity entity, Player viewer) {
    return entity.hasCustomOutlineRendering(viewer);
  }

  @Override
  public @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return AsyncParticles.gpuParticles(group);
  }

  private static final class AsyncParticles {
    static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
      return ConfigHelper.isGpuParticles() && group instanceof GpuParticleGroup gpuGroup
          ? gpuGroup.asyncparticles$getGpuParticles() : null;
    }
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
          variant.source().getBlendFunction(),
          variant.source().getDepthTestFunction(),
          variant.source().getPolygonMode(),
          variant.source().isCull(),
          variant.source().isWriteColor(),
          variant.source().isWriteAlpha(),
          variant.source().isWriteDepth(),
          variant.source().getColorLogic(),
          variant.format(),
          variant.mode(),
          variant.source().getDepthBiasScaleFactor(),
          variant.source().getDepthBiasConstant(),
          variant.source().getSortKey(),
          variant.source().getStencilTest());
    }
  }
}
