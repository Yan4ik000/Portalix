package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.PipelineCache;
import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.clip.PortalClipPipelineCache;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.PortalSurfacePipelines;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.ShotLightPass;
import java.util.LinkedHashSet;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderPipelines.class)
abstract class PortalClipPrecompileMixin {
  @ModifyReturnValue(method = "dynamicPipelinesToPrecompile", at = @At("RETURN"))
  private static Stream<PipelineCache.Key> portalix$precompile(
      Stream<PipelineCache.Key> dynamic, ShaderManager.PipelineCompilationContext context) {
    boolean oit = context.options().improvedTransparency;
    var pipelines = new LinkedHashSet<PipelineCache.Key>();
    dynamic.forEachOrdered(pipelines::add);
    PortalSurfacePipelines.registerPipelines(pipelines::add, oit);
    GunMaterialTypes.registerPipelines(pipelines::add, oit);
    ShotLightPass.registerPipelines(pipelines::add);
    ParticleRenderTypes.registerPipelines(pipelines::add, oit);
    var terrain = TerrainIntegration.INSTANCE;
    var renderer = Minecraft.getInstance().levelRenderer;
    if (terrain != null && renderer != null) terrain.visitTerrainPipelines(renderer, pipelines::add);

    var variants = new LinkedHashSet<PipelineCache.Key>();
    Stream.concat(RenderPipelines.staticPipelinesToPrecompile(), pipelines.stream()).forEachOrdered(key -> {
      var clipped = PortalClipPipelineCache.clipped(key.pipeline());
      if (clipped != key.pipeline()) variants.add(new PipelineCache.Key(clipped, key.subpass()));
      if (oit && key.subpass().renderPassLayout() == RenderPassLayouts.OIT) {
        var subpass = OitRefractionLayers.subpass(key.subpass());
        variants.add(new PipelineCache.Key(key.pipeline(), subpass));
        if (clipped != key.pipeline()) variants.add(new PipelineCache.Key(clipped, subpass));
      }
    });
    pipelines.addAll(variants);
    return pipelines.stream();
  }
}
