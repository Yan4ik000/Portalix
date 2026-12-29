package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class OitRefractionPipeline {
  private OitRefractionPipeline() {}

  public static @Nullable ShaderSource capture(RenderPipeline pipeline, ShaderSource source) {
    var color = pipeline.getColorTargetStates().getFirst();
    if (color == null || color.writeMask() != ColorTargetState.WRITE_ALL
        || !color.blendFunction().equals(Optional.of(BlendFunction.ADDITIVE))
        || !pipeline.getShaderDefines().flags().contains("OIT_ACCUMULATE")) return null;
    return CaptureSource.create(pipeline.getShaders().get(ShaderType.FRAGMENT), source);
  }

  public static RenderPipeline variant(RenderPipeline original, boolean capture) {
    var builder = PipelineVariant.builder(original)
        .withLocation(original.getLocation().withSuffix("_portalix_oit_layers"));
    if (capture) {
      builder.withShaderDefine("PORTALIX_OIT_LAYER_CAPTURE")
          .withBindGroupLayout(BindGroupLayout.builder()
              .withUniform("PortalWaveDepth", UniformType.COMBINED_IMAGE_SAMPLER).build());
    }
    // Both targets accumulate with identical state, also on devices without independent blending.
    return builder.withColorTargetState(1, original.getColorTargetStates().getFirst()).build();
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
