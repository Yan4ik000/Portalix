package dev.portalix.fabric.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import fabric.fun.qu_an.minecraft.asyncparticles.client.addon.GpuParticleGroup;
import fabric.fun.qu_an.minecraft.asyncparticles.client.config.ConfigHelper;
import java.util.Queue;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.jspecify.annotations.Nullable;

public final class FabricClientPlatform implements ClientPlatform {
  @Override
  public void registerReloadListener(Identifier id, PreparableReloadListener listener) {
    var loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
    loader.registerReloader(id, listener);
    loader.addReloaderOrdering(ResourceReloaderKeys.Client.TEXTURES, id);
    loader.addReloaderOrdering(ResourceReloaderKeys.Client.SHADERS, id);
  }

  @Override
  public KeyMapping.Category registerKeyCategory(Identifier id) {
    return KeyMapping.Category.register(id);
  }

  @Override
  public void registerKeyMapping(KeyMapping mapping) {
    KeyBindingHelper.registerKeyBinding(mapping);
  }

  @Override
  public boolean canServerReceive(CustomPacketPayload.Type<?> type) {
    return ClientPlayNetworking.canSend(type);
  }

  @Override
  public void registerRenderEvents() {
    ClientPlatform.registerPipelines(RenderPipelines::register);
    HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original ->
        (graphics, delta) -> {
          original.render(graphics, delta);
          GunRenderEvents.renderCrosshair(graphics);
        });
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
    return new FabricPipeline(variant);
  }

  private static final class FabricPipeline extends RenderPipeline {
    FabricPipeline(PipelineVariant variant) {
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
          variant.source().getSortKey());
    }
  }
}
