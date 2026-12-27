package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.PortalixMod;
import dev.portalix.client.platform.ClientPlatform;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;

final class PortalMarkerPass {
  static final RenderPipeline PIPELINE =
      RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
          .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
          .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN, false))
          .withLocation(PortalixMod.id("pipeline/portal_marker"))
          .withShaderDefine("NO_OVERLAY")
          .withShaderDefine("NO_CARDINAL_LIGHTING")
          .withShaderDefine("ALPHA_CUTOUT", 0.001f)
          .withCull(false)
          .build();

  private PortalMarkerPass() {}

  static RenderSetup.RenderSetupBuilder setup() {
    return RenderSetup.builder(PIPELINE);
  }

  static void submit(OrderedSubmitNodeCollector collector, PortalMarker marker) {
    ClientPlatform.INSTANCE.submit(collector, ClientPlatform.Phase.SOLID,
        new CustomFeatureRenderer.Submit(new PoseStack().last(), marker.type(), marker));
  }
}
