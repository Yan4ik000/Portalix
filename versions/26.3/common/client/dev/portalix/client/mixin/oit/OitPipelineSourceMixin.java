package dev.portalix.client.mixin.oit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;
import dev.portalix.client.portal.render.OitRefractionPipeline;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PipelineBuilder.class)
abstract class OitPipelineSourceMixin {
  @WrapMethod(method = "compilePipeline")
  private CompletableFuture<CompiledRenderPipeline.Pending> portalix$compileRefraction(
      RenderPipeline pipeline, ShaderSource source, Executor executor,
      Operation<CompletableFuture<CompiledRenderPipeline.Pending>> original) {
    var compile = original.call(pipeline, source, executor);
    var targets = pipeline.getColorTargetStates();
    if (targets.size() != 1 || targets.getFirst() == null
        || targets.getFirst().format() != GpuFormat.RGBA16_FLOAT) return compile;

    return new OitRefractionPipeline((PipelineBuilder) (Object) this, pipeline, source)
        .prepare(compile, executor);
  }
}
