package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.util.Optional;

public final class PipelineVariant {
  private PipelineVariant() {}

  public static RenderPipeline.Builder builder(RenderPipeline source) {
    // A snippet has fixed-size binding arrays, even when the source has gaps or fewer outputs.
    var colors = source.getColorTargetStates();
    return RenderPipeline.builder(new RenderPipeline.Snippet(
        source.getShaders(),
        Optional.of(source.getShaderDefines()),
        Optional.of(source.getBindGroupLayouts()),
        colors.toArray(new ColorTargetState[RenderPassLayout.MAX_COLOR_ATTACHMENTS]),
        colors.size(),
        Optional.ofNullable(source.getDepthStencilState()),
        Optional.of(source.getPolygonMode()),
        Optional.of(source.isCull()),
        source.getVertexFormatBindings().toArray(new VertexFormat[CompiledRenderPipeline.CreateInfo.MAX_VERTEX_BUFFERS]),
        Optional.of(source.getPrimitiveTopology()),
        source.pushConstantSize()));
  }
}
