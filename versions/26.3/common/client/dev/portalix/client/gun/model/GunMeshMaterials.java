package dev.portalix.client.gun.model;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.mixin.feature.RenderSetupAccessor;
import dev.portalix.client.mixin.feature.RenderTypeStateAccessor;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class GunMeshMaterials {
  private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();
  private static final Map<OitPipelineSet, OitPipelineSet> OIT_PIPELINES = new IdentityHashMap<>();

  private GunMeshMaterials() {}

  static void preload(RenderType pass) {
    pipeline(pass.pipeline());
  }

  private static RenderPipeline pipeline(RenderPipeline source) {
    return PIPELINES.computeIfAbsent(source, key -> RenderPipelines.register(meshPipeline(key)));
  }

  private static RenderPipeline meshPipeline(RenderPipeline source) {
    IrisShaders.register(source);
    var id = source.getLocation();
    var location = PortalixMod.id("pipeline/mesh_" + id.getNamespace() + "_" + id.getPath());
    return new PipelineVariant(source, location)
        .vertexShader(PortalixMod.id("core/gun_mesh"))
        .geometry(GunVertexAbi.FORMAT.vertex(), PrimitiveTopology.QUADS)
        .build();
  }

  static OitPipelineSet oitPipelines(OitPipelineSet source) {
    return OIT_PIPELINES.computeIfAbsent(source, key -> new OitPipelineSet(
        meshPipeline(key.depthBoundsPipeline()), meshPipeline(key.transmittancePipeline()),
        meshPipeline(key.accumulatePipeline())));
  }

  public static void visitOit(Consumer<OitPipelineSet> visitor) {
    OIT_PIPELINES.values().forEach(visitor);
  }

  static PreparedRenderType prepare(RenderType pass, boolean mesh, GpuBufferSlice transforms) {
    var type = (RenderTypeStateAccessor) pass;
    var setup = type.portalix$state();
    var oit = ((RenderSetupAccessor) (Object) setup).portalix$oitPipelines();
    if (mesh && oit != null) oit = oitPipelines(oit);
    var pipeline = pass.pipeline();
    var client = Minecraft.getInstance();
    var game = client.gameRenderer;
    var textures = setup.prepareTextures(
        client.getTextureManager(), RenderSystem.getSamplerCache(),
        game.overlayTexture().getTextureView(), game.lightmap());
    return new PreparedRenderType(type.portalix$name(), mesh ? pipeline(pipeline) : pipeline, oit, transforms,
        new ScissorState(RenderSystem.getScissorStateForRenderTypeDraws()), textures);
  }
}
