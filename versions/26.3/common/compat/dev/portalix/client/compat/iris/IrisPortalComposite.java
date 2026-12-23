package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.compat.ShaderBackend.PortalDepthTextures;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.ParticleRenderTypes;
import java.util.ArrayList;
import java.util.List;
import net.irisshaders.iris.Iris;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

public final class IrisPortalComposite {
  private static final ScopedValue<Frame> renderFrame = ScopedValue.newInstance();
  private static IrisScenePipeline handPipeline;
  private static IrisScenePipeline preparedEffects;
  private static GpuTextureView worldDepth;
  private static GpuTextureView handDepth;

  private IrisPortalComposite() {}

  private static final class Frame {
    final List<Runnable> surfaces = new ArrayList<>();
    boolean composited;
  }

  public static void renderLevel(Runnable render) {
    // Draws borrow staged geometry from this invocation of LevelRenderer.render.
    ScopedValue.where(renderFrame, new Frame()).run(render);
  }

  public static PortalDepthTextures portalDepthTextures() {
    var pipeline = (IrisScenePipeline) Iris.getPipelineManager().getPipelineNullable();
    var targets = pipeline.portalix$targets();
    var world = targets.getDepthTextureNoHand();
    var hand = targets.getDepthTextureNoTranslucents();
    if (worldDepth == null || worldDepth.texture() != world || handDepth.texture() != hand) {
      closeDepth();
      worldDepth = RenderSystem.getDevice().createTextureView(world);
      handDepth = RenderSystem.getDevice().createTextureView(hand);
      handPipeline = pipeline;
    }
    var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    return new PortalDepthTextures(
        new PreparedRenderType.Texture("PortalWorldDepth", worldDepth, sampler),
        new PreparedRenderType.Texture("PortalHandDepth", handDepth, sampler));
  }

  private static void closeDepth() {
    if (worldDepth != null) worldDepth.close();
    if (handDepth != null) handDepth.close();
    worldDepth = null;
    handDepth = null;
    handPipeline = null;
  }

  @SuppressWarnings("try")
  public static void prepareHandEffects() {
    if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisScenePipeline pipeline)
        || preparedEffects == pipeline || !IrisEffectTarget.supportsColorEffects()) return;
    // The shader pack chooses the hand pass format after resource reload.
    // Compile its variants while the primary world is being prepared.
    try (var ignored = IrisEffectTarget.begin()) {
      var target = IrisEffectTarget.current();
      if (target == null) return;
      var format = target.getColorTexture().getFormat();
      RenderSystem.getCompiledPipeline(IrisEffectTarget.pipeline(GunMaterialTypes.indicatorPipeline(), format));
      ParticleRenderTypes.visitSpritecards(source ->
          RenderSystem.getCompiledPipeline(IrisEffectTarget.pipeline(source, format)));
      PortalSurfaceRenderer.visitEffectPipelines(source ->
          RenderSystem.getCompiledPipeline(IrisEffectTarget.pipeline(source, format)));
      LinearParticleRenderer.visitEffectPipelines(source ->
          RenderSystem.getCompiledPipeline(IrisEffectTarget.pipeline(source, format)));
      preparedEffects = pipeline;
    }
  }

  public static void release(IrisScenePipeline pipeline) {
    if (preparedEffects == pipeline) preparedEffects = null;
    if (handPipeline == pipeline) closeDepth();
  }

  public static void submit(Runnable draw) {
    var frame = renderFrame.isBound() ? renderFrame.get() : null;
    if (frame != null && !frame.composited && IrisShaders.active()) frame.surfaces.add(draw);
    else draw.run();
  }

  public static void finish() {
    var frame = renderFrame.get();
    frame.composited = true;
    frame.surfaces.forEach(Runnable::run);
  }

  public static void clear() {
    preparedEffects = null;
    closeDepth();
  }
}
