package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.render.PortalSurfacePipelines;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.PortalPipelines;
import dev.portalix.client.render.ShotLightPass;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class IrisEffectPipelines {
  private IrisEffectPipelines() {}

  public static void draw(PreparedRenderType draw, ExecuteInfo geometry, RenderTarget target) {
    var color = IrisEffectTarget.color(target);
    var depth = IrisEffectTarget.depth(target);
    var layout = PortalPipelines.colorDepth(color.texture().getFormat(), depth.texture().getFormat());
    try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        draw::name, layout, color, Optional.empty(), depth, OptionalDouble.empty())) {
      draw.drawFromBuffer(geometry, pass);
    }
  }

  public static void prepare(RenderTarget target) {
    var format = target.getColorTexture().getFormat();
    var colorDepth = PortalPipelines.colorDepth(format, target.getDepthTexture().getFormat()).subpass(0);
    var color = PortalPipelines.color(format).subpass(0);
    RenderSystem.getCompiledPipeline(GunMaterialTypes.indicatorPipeline(), colorDepth);
    ParticleRenderTypes.visitSpritecards(source -> RenderSystem.getCompiledPipeline(source, colorDepth));
    PortalSurfacePipelines.visitEffectPipelines(source -> RenderSystem.getCompiledPipeline(source, colorDepth));
    ShotLightPass.visitEffectPipelines(source -> RenderSystem.getCompiledPipeline(source, color));
  }
}
