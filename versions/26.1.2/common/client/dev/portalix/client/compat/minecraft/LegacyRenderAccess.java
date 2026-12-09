package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class LegacyRenderAccess {
  private LegacyRenderAccess() {}

  public static RenderPipeline.Builder translucent(RenderPipeline.Builder builder) {
    return builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false));
  }

  public static RenderPipeline.Builder marker(RenderPipeline.Builder builder) {
    return builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN, false));
  }

  public static RenderPipeline.Builder screenComposite(RenderPipeline.Builder builder) {
    return builder.withColorTargetState(ColorTargetState.DEFAULT);
  }

  public static OutputTarget outputTarget(RenderType type) {
    return type.outputTarget();
  }

  public static RenderPipeline meshMaterial(
      PipelineVariant variant, RenderPipeline source, Identifier meshShader) {
    return variant.build();
  }
}
