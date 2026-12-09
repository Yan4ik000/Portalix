package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class LegacyRenderAccess {
  private LegacyRenderAccess() {}

  public static RenderPipeline.Builder translucent(RenderPipeline.Builder builder) {
    return builder.withBlend(BlendFunction.TRANSLUCENT)
        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false);
  }

  public static RenderPipeline.Builder marker(RenderPipeline.Builder builder) {
    return builder.withBlend(BlendFunction.TRANSLUCENT)
        .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST).withDepthWrite(false);
  }

  public static RenderPipeline.Builder screenComposite(RenderPipeline.Builder builder) {
    return builder.withoutBlend().withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false);
  }

  public static OutputTarget outputTarget(RenderType type) {
    return MinecraftRenderAccess.outputTarget(type);
  }

  public static RenderPipeline meshMaterial(
      PipelineVariant variant, RenderPipeline source, Identifier meshShader) {
    if (Identifier.withDefaultNamespace("core/entity").equals(source.getFragmentShader()))
      variant.fragmentShader(meshShader);
    return variant.build();
  }
}
