package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.minecraft.LegacyRenderAccess;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.render.PortalRenderQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;

final class PortalMarkerPass {
  static final RenderPipeline PIPELINE =
      LegacyRenderAccess.marker(RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET))
          .withLocation(PortalixMod.id("pipeline/portal_marker"))
          .withShaderDefine("NO_OVERLAY")
          .withShaderDefine("NO_CARDINAL_LIGHTING")
          .withShaderDefine("ALPHA_CUTOUT", 0.001f)
          .withCull(false)
          .build();
  private static final PortalRenderQueue.Feature<PortalMarker> FEATURE = new PortalRenderQueue.Feature<>(markers -> {
    var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
    for (var marker : markers) {
      marker.draw(buffers.getBuffer(marker.type()));
      buffers.endBatch(marker.type());
    }
  });

  private PortalMarkerPass() {}

  static RenderSetup.RenderSetupBuilder setup() {
    return RenderSetup.builder(PIPELINE);
  }

  static void submit(OrderedSubmitNodeCollector collector, PortalMarker marker) {
    PortalRenderQueue.of(collector).add(ClientPlatform.Phase.BEFORE_ENTITIES, FEATURE, marker);
  }
}
