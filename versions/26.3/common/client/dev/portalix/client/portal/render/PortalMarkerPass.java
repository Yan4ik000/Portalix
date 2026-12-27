package dev.portalix.client.portal.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.PortalixMod;
import dev.portalix.client.platform.ClientPlatform;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;

final class PortalMarkerPass {
  static {
    // Load the vanilla custom geometry submission along with the marker pipeline.
    CustomFeatureRenderer.class.getNestMembers();
  }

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
