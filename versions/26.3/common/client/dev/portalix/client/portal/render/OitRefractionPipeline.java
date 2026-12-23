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
import dev.portalix.client.render.GlslSource;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.ShadercIncludeResult;

public final class OitRefractionPipeline implements AutoCloseable {
  private static final ShaderDefines CAPTURE =
      ShaderDefines.builder().define("PORTALIX_OIT_LAYER_CAPTURE").build();
  private static final Identifier OIT_SAMPLE = Identifier.withDefaultNamespace("oit_sample.glsl");
  private static final Pattern SAMPLE_FUNCTION =
      Pattern.compile("\\bvec4\\s+sampleColorForAccumulation\\s*\\(\\s*vec4\\s+color\\s*\\)\\s*\\{");
  private static final Pattern COLOR_OUTPUT =
      Pattern.compile("\\blayout\\s*\\(\\s*location\\s*=\\s*0\\s*\\)\\s*out\\s+vec4\\s+fragColor\\b");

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
      String namespace = id.getNamespace();
      if (!namespace.equals("minecraft") && !namespace.equals("sodium")
          && !namespace.equals("portalix")) return null;

      String source = original.getShader(id, ShaderType.FRAGMENT);
      if (source == null) return null;
      boolean portalParticle = namespace.equals("portalix")
          && source.contains("writePortalParticle(");
      if (!portalParticle && (!COLOR_OUTPUT.matcher(source).find()
          || !source.contains("sampleColorForAccumulation(") || source.contains("gl_FragDepth"))) return null;

      var parsed = new GlslSource(source);
      int main = parsed.function("void", "main");
      if (main < 0) return null;
      String name = parsed.uniqueIdentifier("portalix_oitOriginalMain");
      String patched = source.substring(0, main) + name + source.substring(main + "main".length())
          + """

          #ifdef PORTALIX_OIT_LAYER_CAPTURE
          uniform sampler2D PortalWaveDepth;
          layout(location = 1) out vec4 portalix_oitForeground;

          void main() {
              %s();
              ivec2 pixel = ivec2(gl_FragCoord.xy);
              float split = texelFetch(PortalWaveDepth, pixel, 0).r;
              portalix_oitForeground = split > 0.0 && %s > split
                  ? vec4(fragColor.rgb, portalix_oitAbsorbance) : vec4(0.0);
          }
          #endif
          """.formatted(name, portalParticle ? "gl_FragDepth" : "gl_FragCoord.z");

      var originalInclude = original.getInclude(OIT_SAMPLE);
      if (originalInclude == null) return null;
      var result = ShadercIncludeResult.create(originalInclude.includeResultPtr());
      String utility = MemoryUtil.memUTF8(result.content(), Math.toIntExact(result.content_length()));
      var function = SAMPLE_FUNCTION.matcher(utility);
      if (!function.find()) return null;
      String patchedUtility = utility.substring(0, function.start()) + """
          #ifdef PORTALIX_OIT_LAYER_CAPTURE
          float portalix_oitAbsorbance = 0.0;
          #endif
          """
          + utility.substring(function.start(), function.end()) + """

          #if defined(PORTALIX_OIT_LAYER_CAPTURE) && !defined(OIT_ADDITIVE)
              portalix_oitAbsorbance = toAbsorbance(1.0 - color.a);
          #endif
          """
          + utility.substring(function.end());
      return new CaptureSource(original, id, patched, CachedIncludeSource.create(OIT_SAMPLE, patchedUtility));
    }

    @Override
    public String getShader(Identifier id, ShaderType type) {
      return type == ShaderType.FRAGMENT && fragment.equals(id)
          ? fragmentSource : original.getShader(id, type);
    }

    @Override
    public CachedIncludeSource getInclude(Identifier id) {
      return OIT_SAMPLE.equals(id) ? include : original.getInclude(id);
    }

    @Override
    public void close() {
      include.close();
    }
  }
}
