package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.portalix.PortalixMod;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.render.PortalLevelDraws;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.resources.Identifier;

public final class IrisEffectDraw {
  private static final Identifier EFFECT_PARTICLE = PortalixMod.id("core/effect_particle");
  private static final Identifier GUN_INDICATOR = PortalixMod.id("core/gun_indicator");

  private IrisEffectDraw() {}

  public static boolean defer(PreparedRenderType draw, ExecuteInfo geometry, Identifier shader) {
    if (ImmediateState.bypass || !(EFFECT_PARTICLE.equals(shader) || GUN_INDICATOR.equals(shader)))
      return false;
    if (IrisShaders.shadowPass()) return true;
    if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline iris)
        || !iris.shouldOverrideShaders()) return false;
    var projection = RenderSystem.getProjectionMatrixBuffer();
    var projectionType = RenderSystem.getProjectionType();
    var clip = PortalClipping.active() ? PortalClipping.uniform() : null;
    Runnable effect = () -> PortalClipping.withUniform(clip,
        () -> drawEffect(draw, geometry, projection, projectionType));
    Runnable flush = () -> {
      if (IrisEffectTarget.supportsColorEffects()) effect.run();
      else IrisEffectTarget.deferDraw(effect);
    };
    if (!IrisEffectTarget.enqueue(flush)) PortalLevelDraws.afterTerrain(flush);
    return true;
  }

  @SuppressWarnings("try")
  private static void drawEffect(PreparedRenderType draw, ExecuteInfo geometry,
      GpuBufferSlice projection, ProjectionType projectionType) {
    var previousProjection = RenderSystem.getProjectionMatrixBuffer();
    var previousType = RenderSystem.getProjectionType();
    try (var ignored = IrisEffectTarget.begin()) {
      RenderSystem.setProjectionMatrix(projection, projectionType);
      IrisEffectPipelines.draw(draw, geometry, Minecraft.getInstance().gameRenderer.mainRenderTarget());
    } finally {
      RenderSystem.setProjectionMatrix(previousProjection, previousType);
    }
  }
}
