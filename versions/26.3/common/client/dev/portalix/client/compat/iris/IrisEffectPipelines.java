package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.render.PortalSurfacePipelines;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.ShotLightPass;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class IrisEffectPipelines {
  private static final Map<PipelineFormat, RenderPipeline> pipelines = new HashMap<>();

  private IrisEffectPipelines() {}

  public static RenderPipeline pipeline(RenderPipeline source, GpuFormat format) {
    if (source.getColorTargetStates().getFirst().format() == format) return source;
    return pipelines.computeIfAbsent(new PipelineFormat(source, format), key ->
        new PipelineVariant(key.source, PortalixMod.id("pipeline/iris/"
            + key.source.getLocation().getNamespace() + "/" + key.source.getLocation().getPath()
            + "/" + key.format.name().toLowerCase(Locale.ROOT)))
            .colorFormat(key.format).build());
  }

  private record PipelineFormat(RenderPipeline source, GpuFormat format) {}

  public static void draw(PreparedRenderType draw, ExecuteInfo geometry, RenderTarget target) {
    var color = IrisEffectTarget.color(target);
    var pipeline = IrisEffectPipelines.pipeline(draw.pipeline(), color.texture().getFormat());
    var prepared = new PreparedRenderType(draw.name(), pipeline, null,
        draw.dynamicTransforms(), draw.scissorState(), draw.textures());
    try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
        prepared::name, color, Optional.empty(), IrisEffectTarget.depth(target), OptionalDouble.empty())) {
      prepared.drawFromBuffer(geometry, pass);
    }
  }

  public static void prepare(RenderTarget target) {
    var format = target.getColorTexture().getFormat();
    RenderSystem.getCompiledPipeline(pipeline(GunMaterialTypes.indicatorPipeline(), format));
    ParticleRenderTypes.visitSpritecards(source ->
        RenderSystem.getCompiledPipeline(pipeline(source, format)));
    PortalSurfacePipelines.visitEffectPipelines(source ->
        RenderSystem.getCompiledPipeline(pipeline(source, format)));
    ShotLightPass.visitEffectPipelines(source ->
        RenderSystem.getCompiledPipeline(pipeline(source, format)));
  }

  // The device cache keys compiled pipelines by identity. Level resets release
  // framebuffers but must keep the same descriptors until the shader cache changes.
  public static void clear() {
    pipelines.clear();
  }
}
