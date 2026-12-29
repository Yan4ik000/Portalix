package dev.portalix.client.mixin.oit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPipeline;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PipelineBuilder.class)
abstract class OitPipelineSourceMixin {
  @WrapMethod(method = "generateBackendCreateInfo")
  private CompiledRenderPipeline.CreateInfo portalix$compileRefraction(
      RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource source,
      Operation<CompiledRenderPipeline.CreateInfo> original) {
    if (!OitRefractionLayers.captures(subpass)) return original.call(pipeline, subpass, source);

    // Keep the pipeline identity and the cache lifetime of the caller. The extra
    // output belongs only to the extended accumulation subpass.
    try (var capture = OitRefractionPipeline.capture(pipeline, source)) {
      var variant = OitRefractionPipeline.variant(pipeline, capture != null);
      return original.call(variant, subpass, capture == null ? source : capture);
    }
  }
}
