package dev.portalix.client.gun.model;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.mixin.feature.RenderSetupAccessor;
import dev.portalix.client.mixin.feature.RenderTypeStateAccessor;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

final class GunMeshMaterials {
  private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();

  private GunMeshMaterials() {}

  static void preload(RenderType pass) {
    var state = ((RenderTypeStateAccessor) pass).portalix$state();
    mesh(((RenderSetupAccessor) (Object) state).portalix$pipeline().apply(null));
  }

  private static RenderPipeline mesh(RenderPipeline source) {
    if (source == null) return null;
    return PIPELINES.computeIfAbsent(source, pipeline -> {
      IrisShaders.register(pipeline);
      var id = pipeline.getLocation();
      return PipelineVariant.builder(pipeline)
          .withLocation(PortalixMod.id("pipeline/mesh_" + id.getNamespace() + "_" + id.getPath()))
          .withVertexShader(PortalixMod.id("core/gun_mesh"))
          .withVertexBinding(0, GunVertexAbi.FORMAT.vertex())
          .withPrimitiveTopology(PrimitiveTopology.QUADS)
          .build();
    });
  }

  static void register(Consumer<PipelineCache.Key> register,
      Function<OitStage, RenderPipeline> provider, boolean oit) {
    register.accept(new PipelineCache.Key(mesh(provider.apply(null)), RenderPassLayouts.COLOR_DEPTH.subpass(0)));
    if (oit) {
      for (var stage : OitStage.values())
        register.accept(new PipelineCache.Key(mesh(provider.apply(stage)), stage.subpass()));
    }
  }

  static PreparedRenderType prepare(RenderType pass, boolean mesh, GpuBufferSlice transforms) {
    var type = (RenderTypeStateAccessor) pass;
    var setup = type.portalix$state();
    var provider = ((RenderSetupAccessor) (Object) setup).portalix$pipeline();
    var client = Minecraft.getInstance();
    var game = client.gameRenderer;
    var textures = setup.prepareTextures(
        client.getTextureManager(), RenderSystem.getSamplerCache(),
        game.overlayTexture().getTextureView(), game.lightmap());
    return new PreparedRenderType(type.portalix$name(),
        mesh ? stage -> mesh(provider.apply(stage)) : provider, transforms, textures);
  }
}
