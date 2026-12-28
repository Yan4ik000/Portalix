package dev.portalix.client.portal.render;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

public final class OitRefractionPipeline implements AutoCloseable {
  private static final ShaderDefines CAPTURE =
      ShaderDefines.builder().define("PORTALIX_OIT_LAYER_CAPTURE").build();

  private final PipelineBuilder compiler;
  private final RenderPipeline original;
  private final ShaderSource shaders;
  private CompiledRenderPipeline variant;
  private boolean capturing;

  public OitRefractionPipeline(PipelineBuilder compiler, RenderPipeline original, ShaderSource shaders) {
    this.compiler = compiler;
    this.original = original;
    this.shaders = shaders;
  }

  public CompletableFuture<CompiledRenderPipeline.Pending> prepare(
      CompletableFuture<CompiledRenderPipeline.Pending> ordinary, Executor executor) {
    // Sodium creates its terrain programs after shader reload. Compile the companion with
    // the actual pipeline, including its clip defines, and give both the same lifetime.
    var companion = original.getShaderDefines().flags().contains("OIT_ACCUMULATE")
            && Minecraft.getInstance().options.improvedTransparency().get()
            && OitRefractionLayers.supported()
        ? compile(executor)
        : CompletableFuture.completedFuture(CompiledRenderPipeline.Pending.NULL);
    return ordinary.thenCombine(companion, (pending, layers) -> () -> {
      var compiled = pending.finishCompile();
      try {
        variant = layers.finishCompile();
      } catch (RuntimeException | Error failure) {
        if (compiled != null) compiled.close();
        throw failure;
      }
      if (compiled == null) close();
      else ((OitRefractionCompiledPipeline) compiled).portalix$setVariant(this);
      return compiled;
    });
  }

  public CompiledRenderPipeline get(OitRefractionLayers layers) {
    // The transparency setting can change without rebuilding the shader cache.
    if (variant == null && !capturing) variant = compile(Runnable::run).join().finishCompile();
    if (variant == null && capturing) {
      capturing = false;
      variant = compiler.compilePipeline(variant(original, false), shaders, Runnable::run)
          .join().finishCompile();
    }
    if (variant == null) {
      throw new IllegalStateException("Could not compile OIT attachment variant of " + original.getLocation());
    }
    if (!capturing) layers.markIncomplete();
    return variant;
  }

  private static boolean canCapture(RenderPipeline pipeline) {
    var colors = pipeline.getColorTargetStates();
    if (colors.size() != 1) return false;
    var color = colors.getFirst();
    return color != null && color.format() == OitRefractionLayers.FOREGROUND_FORMAT
        && color.writeMask() == ColorTargetState.WRITE_ALL
        && color.blendFunction().equals(Optional.of(BlendFunction.ADDITIVE))
        && pipeline.getShaderDefines().flags().contains("OIT_ACCUMULATE");
  }

  private CompletableFuture<CompiledRenderPipeline.Pending> compile(Executor executor) {
    var source = canCapture(original)
        ? CaptureSource.create(original.getShaders().get(ShaderType.FRAGMENT), shaders)
        : null;
    capturing = source != null;
    if (source == null) return compiler.compilePipeline(variant(original, false), shaders, executor);
    try {
      return compiler.compilePipeline(variant(original, true), source, executor)
          .whenComplete((pending, failure) -> source.close());
    } catch (RuntimeException | Error failure) {
      source.close();
      throw failure;
    }
  }

  private static RenderPipeline variant(RenderPipeline original, boolean capture) {
    var builder = new PipelineVariant(original, original.getLocation().withSuffix("_portalix_oit_layers"));
    if (capture) {
      builder.shaderDefines(CAPTURE).bindGroupLayout(BindGroupLayout.builder()
          .withUniform("PortalWaveDepth", UniformType.COMBINED_IMAGE_SAMPLER).build());
    }
    var color = original.getColorTargetStates().getFirst();
    // Keep blend and write state identical on all attachments for devices without independent blending.
    builder.appendColorTargets(List.of(
        new ColorTargetState(color.blendFunction(), OitRefractionLayers.FOREGROUND_FORMAT, color.writeMask())));
    return builder.build();
  }

  @Override
  public void close() {
    if (variant != null) variant.close();
  }

  private record CaptureSource(
      ShaderSource original, Identifier fragment, String fragmentSource, CachedIncludeSource include)
      implements ShaderSource {

    static CaptureSource create(Identifier id, ShaderSource original) {
      if (id == null) return null;
      String source = original.getShader(id, ShaderType.FRAGMENT);
      var include = original.getInclude(OitLayerCapture.OIT_SAMPLE);
      if (source == null || include == null) return null;
      var capture = OitLayerCapture.patch(id, source, include.includeResultPtr());
      return capture == null ? null : new CaptureSource(original, id, capture.fragment(),
          CachedIncludeSource.create(OitLayerCapture.OIT_SAMPLE, capture.include()));
    }

    @Override
    public String getShader(Identifier id, ShaderType type) {
      return type == ShaderType.FRAGMENT && fragment.equals(id)
          ? fragmentSource : original.getShader(id, type);
    }

    @Override
    public CachedIncludeSource getInclude(Identifier id) {
      return OitLayerCapture.OIT_SAMPLE.equals(id) ? include : original.getInclude(id);
    }

    @Override
    public void close() {
      include.close();
    }
  }
}
