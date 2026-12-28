package dev.portalix.client.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceDescriptor;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.PortalixMod;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.render.PortalBackgroundCopy;
import dev.portalix.client.portal.render.PortalScreenRegion;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Vector4f;

public final class LinearParticleRenderer
    extends RenderTypeFeatureRenderer<LinearParticleRenderer.Submit> {
  public static final FeatureRendererType<Submit> TYPE =
      FeatureRendererType.create("portalix_shot_light");
  private static final RenderPipeline COMPOSITE =
      RenderPipeline.builder()
          .withLocation(PortalixMod.id("pipeline/shot_light_composite"))
          .withVertexShader("core/screenquad")
          .withFragmentShader(PortalixMod.id("core/shot_light_composite"))
          .withBindGroupLayout(
              BindGroupLayout.builder().withSampler("Background").withSampler("Light").build())
          .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
          .withColorTargetState(ColorTargetState.DEFAULT)
          .withCull(false)
          .build();

  private final ShotLightPool<Targets> targets = new ShotLightPool<>();
  private final List<ParticleScreenBounds> groupBounds = new ArrayList<>();

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    register.accept(COMPOSITE);
  }

  public static void warmupPipelines() {
    var device = RenderSystem.getDevice();
    device.precompilePipeline(COMPOSITE);
    if (IrisShaders.active()) return;
    var main = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var format = main.getColorTexture().getFormat();
    var dummyTexture = device.createTexture("Portal light warmup sampler",
        GpuTexture.USAGE_TEXTURE_BINDING, format, 1, 1, 1, 1);
    var dummyView = device.createTextureView(dummyTexture);
    var output = device.createTexture("Portal light warmup target",
        GpuTexture.USAGE_RENDER_ATTACHMENT, format, 1, 1, 1, 1);
    var outputView = device.createTextureView(output);
    try (var pass = device.createCommandEncoder().createRenderPass(
        () -> "Portal shot light warmup", outputView, Optional.empty())) {
      pass.setPipeline(COMPOSITE);
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      pass.bindTexture("Background", dummyView, sampler);
      pass.bindTexture("Light", dummyView, sampler);
      pass.draw(3, 1, 0, 0);
    } finally {
      outputView.close();
      output.close();
      dummyView.close();
      dummyTexture.close();
    }
  }

  public static void submit(
      OrderedSubmitNodeCollector collector,
      PoseStack pose,
      RenderType renderType,
      SubmitNodeCollector.CustomGeometryRenderer geometry) {
    ClientPlatform.INSTANCE.submit(collector,
        Phase.AFTER_TERRAIN,
        new Submit(pose.last().copy(), renderType, geometry));
  }

  public record Submit(
      PoseStack.Pose pose,
      RenderType renderType,
      SubmitNodeCollector.CustomGeometryRenderer geometry)
      implements SubmitNode {
    @Override
    public FeatureRendererType<Submit> featureType() {
      return TYPE;
    }
  }

  @Override
  protected void buildGroup(FeatureFrameContext context, List<Submit> submits) {
    var tracker = ModResourceReload.bundledParticleShaders() ? new BoundsTracker() : null;
    for (Submit submit : submits) {
      var vertices = getVertexBuilder(submit.renderType);
      if (tracker != null) vertices = tracker.wrap(vertices);
      submit.geometry.render(submit.pose, vertices);
    }
    groupBounds.add(tracker == null ? ParticleScreenBounds.FULL_SCREEN
        : tracker.project(PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrixCopy())));
  }

  @Override
  public void executeGroup(
      FeatureFrameContext context, int groupIndex, List<Submit> submits, boolean strictlyOrdered) {
    if (IrisShaders.shadowPass()) return;
    var bounds = groupBounds.get(groupIndex);
    if (bounds == null) return;
    Runnable particles = () -> super.executeGroup(context, groupIndex, submits, strictlyOrdered);
    var target = submits.getFirst().renderType.outputTarget().getRenderTarget();
    if (!IrisEffectTarget.supportsColorEffects()) {
      var replay = IrisEffectTarget.captureDraws(particles);
      if (replay != null) {
        var scissor = scissor();
        IrisEffectTarget.deferDraw(() -> executeParticles(target, bounds, scissor, replay));
      }
    } else executeParticles(target, bounds, scissor(), particles);
  }

  private static PortalScreenRegion scissor() {
    var state = RenderSystem.getScissorStateForRenderTypeDraws();
    return state.enabled() ? new PortalScreenRegion(state.x(), state.y(), state.width(), state.height()) : null;
  }

  @SuppressWarnings("try")
  private void executeParticles(
      RenderTarget target, ParticleScreenBounds bounds, PortalScreenRegion scissor, Runnable particles) {
    try (var ignored = IrisEffectTarget.begin()) {
      composite(target, bounds, scissor, particles);
    }
  }

  @SuppressWarnings("try")
  private void composite(
      RenderTarget target, ParticleScreenBounds bounds, PortalScreenRegion scissor, Runnable particles) {
    var previousColor = RenderSystem.outputColorTextureOverride;
    var previousDepth = RenderSystem.outputDepthTextureOverride;
    var color = previousColor != null ? previousColor : target.getColorTextureView();
    var region = bounds.area(color.getWidth(0), color.getHeight(0), scissor);
    if (region == null) return;
    try (var use = targets.acquire(TargetDescription.of(color.texture()))) {
      composite(color, previousDepth != null ? previousDepth : target.getDepthTextureView(),
          region, particles, use.targets());
    }
  }

  @SuppressWarnings("try")
  private void composite(GpuTextureView color, GpuTextureView depth, PortalScreenRegion region,
      Runnable particles, Targets scratch) {
    var encoder = RenderSystem.getDevice().createCommandEncoder();
    PortalBackgroundCopy.copy(encoder, color.texture(), scratch.background().texture(),
        region.x(), region.y(), region.width(), region.height());
    try (var clear = encoder.createRenderPass(() -> "Clear portal shot light", scratch.light(),
        Optional.of(new Vector4f(0.0F)), null, OptionalDouble.empty(),
        new RenderPass.RenderArea(region.x(), region.y(), region.width(), region.height()))) {}
    var previousColor = RenderSystem.outputColorTextureOverride;
    var previousDepth = RenderSystem.outputDepthTextureOverride;
    try {
      RenderSystem.outputColorTextureOverride = scratch.light();
      RenderSystem.outputDepthTextureOverride = depth;
      particles.run();
    } finally {
      RenderSystem.outputColorTextureOverride = previousColor;
      RenderSystem.outputDepthTextureOverride = previousDepth;
    }
    try (var pass =
        encoder.createRenderPass(() -> "Portal shot light composite", color, Optional.empty())) {
      pass.setPipeline(IrisEffectTarget.pipeline(COMPOSITE, color.texture().getFormat()));
      pass.enableScissor(region.x(), region.y(), region.width(), region.height());
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      pass.bindTexture("Background", scratch.background(), sampler);
      pass.bindTexture("Light", scratch.light(), sampler);
      pass.draw(3, 1, 0, 0);
    }
  }

  @Override
  public void finishExecute(FeatureFrameContext context) {
    super.finishExecute(context);
    groupBounds.clear();
  }

  private static final class BoundsTracker extends ParticleScreenBounds.Tracker {
    @Override
    public VertexConsumer setLineWidth(float width) {
      delegate.setLineWidth(width);
      return this;
    }
  }

  private record Targets(GpuTextureView light, GpuTextureView background) {}

  private record TargetDescription(int width, int height, GpuFormat format)
      implements ResourceDescriptor<Targets> {
    static TargetDescription of(GpuTexture source) {
      var format = switch (source.getFormat()) {
        case RGB8_UNORM -> GpuFormat.RGBA8_UNORM;
        case RGB8_SNORM -> GpuFormat.RGBA8_SNORM;
        case RGB16_UNORM -> GpuFormat.RGBA16_UNORM;
        case RGB16_SNORM -> GpuFormat.RGBA16_SNORM;
        case RGB16_FLOAT -> GpuFormat.RGBA16_FLOAT;
        case RGB32_FLOAT -> GpuFormat.RGBA32_FLOAT;
        default -> source.getFormat();
      };
      return new TargetDescription(source.getWidth(0), source.getHeight(0), format);
    }

    @Override
    public Targets allocate() {
      var light = create("Portal shot light",
          GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA16_FLOAT);
      try {
        return new Targets(light, create("Portal shot background",
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, format));
      } catch (RuntimeException | Error failure) {
        close(light);
        throw failure;
      }
    }

    @Override
    public void free(Targets targets) {
      try {
        close(targets.background());
      } finally {
        close(targets.light());
      }
    }

    private GpuTextureView create(String name, int usage, GpuFormat format) {
      var device = RenderSystem.getDevice();
      var texture = device.createTexture(name, usage, format, width, height, 1, 1);
      try {
        return device.createTextureView(texture);
      } catch (RuntimeException | Error failure) {
        texture.close();
        throw failure;
      }
    }

    private static void close(GpuTextureView view) {
      var texture = view.texture();
      try {
        view.close();
      } finally {
        texture.close();
      }
    }
  }

  @Override
  public void close() {
    targets.close();
  }
}
