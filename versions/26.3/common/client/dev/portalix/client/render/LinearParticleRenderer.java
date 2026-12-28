package dev.portalix.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceDescriptor;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.portal.render.PortalBackgroundCopy;
import dev.portalix.client.portal.render.PortalLevelDraws;
import dev.portalix.client.portal.render.PortalScreenRegion;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class LinearParticleRenderer
    implements FeatureRenderer<LinearParticleRenderer.Submit> {
  public static final FeatureRendererType<Submit> TYPE =
      FeatureRendererType.create("portalix_shot_light");
  private final ShotLightPool<Targets> targets = new ShotLightPool<>();
  private final List<Group> groups = new ArrayList<>();
  private final List<OitGroup> oitGroups = new ArrayList<>();

  public static void warmupPipelines() {
    ShotLightPass.warmup();
    if (IrisShaders.active()) return;
    var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var device = RenderSystem.getDevice();
    var dummyTexture = device.createTexture("Portal light warmup sampler",
        GpuTexture.USAGE_TEXTURE_BINDING, main.getColorTexture().getFormat(), 1, 1, 1, 1);
    var dummyView = device.createTextureView(dummyTexture);
    var output = device.createTexture("Portal light warmup target",
        GpuTexture.USAGE_RENDER_ATTACHMENT, main.getColorTexture().getFormat(), 1, 1, 1, 1);
    var outputView = device.createTextureView(output);
    try (var pass = ShotLightPass.composite(device.createCommandEncoder(), outputView)) {
      ShotLightPass.bindComposite(pass, output.getFormat());
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      pass.setUniform("Background", dummyView, sampler);
      pass.setUniform("Light", dummyView, sampler);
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
  public void prepareGroup(FeatureFrameContext context, List<Submit> submits, boolean strictlyOrdered) {
    var tracker = ModResourceReload.bundledParticleShaders() ? new BoundsTracker() : null;
    var buffer = context.stagedVertexBuffer();
    var batches = new LinkedHashMap<RenderType, Batch>();
    for (Submit submit : submits) {
      var batch = batches.computeIfAbsent(submit.renderType, material -> new Batch(
          material.prepare(), buffer.appendDraw(material.format(), material.primitiveTopology())));
      var vertices = buffer.getVertexBuilder(batch.geometry);
      if (tracker != null) vertices = tracker.wrap(vertices);
      submit.geometry.render(submit.pose, vertices);
    }
    for (var batch : batches.values()) buffer.requestIndexCount(batch.geometry);
    var bounds = tracker == null ? ParticleScreenBounds.FULL_SCREEN
        : tracker.project(PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrixCopy()));
    groups.add(new Group(bounds, new ArrayList<>(batches.values())));
  }

  @Override
  public void executeGroup(
      FeatureFrameContext context, OitStage stage, RenderPass pass, int groupIndex,
      List<Submit> submits, boolean strictlyOrdered) {
    if (IrisShaders.shadowPass() || stage != null && stage != OitStage.ACCUMULATE) return;
    var group = groups.get(groupIndex);
    if (group.bounds == null) return;
    var draws = new ArrayList<Draw>(group.batches.size());
    for (var batch : group.batches) {
      var info = context.stagedVertexBuffer().getExecuteInfo(batch.geometry);
      if (info != null) draws.add(new Draw(batch.material, info));
    }
    if (draws.isEmpty()) return;

    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var scissor = ShotLightPass.scissor();
    if (stage == OitStage.ACCUMULATE) {
      var area = group.bounds.area(target.width, target.height, scissor);
      if (area != null) {
        oitGroups.add(new OitGroup(area, draws));
      }
      return;
    }

    PortalLevelDraws.afterTerrain(() -> {
      if (IrisEffectTarget.supportsColorEffects()) {
        executeParticles(target, group.bounds, scissor, draws);
      } else {
        var projection = RenderSystem.getProjectionMatrixBuffer();
        var projectionType = RenderSystem.getProjectionType();
        IrisEffectTarget.deferDraw(() -> {
          var previous = RenderSystem.getProjectionMatrixBuffer();
          var previousType = RenderSystem.getProjectionType();
          RenderSystem.setProjectionMatrix(projection, projectionType);
          try {
            executeParticles(target, group.bounds, scissor, draws);
          } finally {
            RenderSystem.setProjectionMatrix(previous, previousType);
          }
        });
      }
    });
  }

  @SuppressWarnings("try")
  private void executeParticles(
      RenderTarget target, ParticleScreenBounds bounds, PortalScreenRegion scissor, List<Draw> particles) {
    try (var ignored = IrisEffectTarget.begin()) {
      composite(target, bounds, scissor, particles);
    }
  }

  private void composite(
      RenderTarget target, ParticleScreenBounds bounds, PortalScreenRegion scissor, List<Draw> particles) {
    var color = IrisEffectTarget.color(target);
    var area = bounds.area(color.getWidth(0), color.getHeight(0), scissor);
    if (area == null) return;
    var region = new RenderPass.RenderArea(area.x(), area.y(), area.width(), area.height());
    try (var use = targets.acquire(TargetDescription.of(color.texture()))) {
      var scratch = use.targets();
      var encoder = RenderSystem.getDevice().createCommandEncoder();
      try (var pass = ShotLightPass.light(encoder, scratch.light(), IrisEffectTarget.depth(target), region)) {
        for (var particle : particles) {
          particle.material.drawFromBuffer(particle.geometry, pass);
        }
      }
      compositeLight(color, region, scratch);
    }
  }

  @Override
  public void finishPrepare(FeatureFrameContext context) {
    var renderer = Minecraft.getInstance().gameRenderer;
    if (!renderer.useImprovedTransparency() || IrisShaders.shadowPass() || groups.isEmpty()) return;
    // The OIT pass needs opaque depth before the draw scissor is available.
    var target = renderer.mainRenderTarget();
    PortalScreenRegion bounds = null;
    for (var group : groups) {
      if (group.bounds == null) continue;
      var area = group.bounds.area(target.width, target.height, null);
      if (area != null) bounds = area.union(bounds);
    }
    if (bounds != null) PortalLevelDraws.oitLight(bounds, this::drawOit);
  }

  private void drawOit(PortalLevelDraws.OitInputs inputs) {
    if (oitGroups.isEmpty()) return;
    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var color = target.getColorTextureView();
    PortalScreenRegion bounds = null;
    for (var group : oitGroups) bounds = group.area.union(bounds);
    var region = new RenderPass.RenderArea(bounds.x(), bounds.y(), bounds.width(), bounds.height());
    var use = targets.acquire(TargetDescription.of(color.texture()));
    PortalLevelDraws.releaseOitLightAfterRender(use::close);
    var scratch = use.targets();
    var encoder = RenderSystem.getDevice().createCommandEncoder();
    try (var pass = ShotLightPass.light(encoder, scratch.light(), inputs.opaqueDepth(), region)) {
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      pass.setUniform("DepthBoundsSampler", inputs.depthBounds(), sampler);
      for (int i = 0; i < inputs.transmittance().size(); i++) {
        pass.setUniform(ShotLightPass.TRANSMITTANCE + i, inputs.transmittance().get(i), sampler);
      }
      for (var group : oitGroups) {
        for (var particle : group.particles) {
          particle.material.drawFromBufferOit(particle.geometry, OitStage.ACCUMULATE, pass);
        }
      }
    }
    PortalLevelDraws.afterTerrain(() -> compositeLight(color, region, scratch));
  }

  private void compositeLight(GpuTextureView color, RenderPass.RenderArea region, Targets scratch) {
    var encoder = RenderSystem.getDevice().createCommandEncoder();
    PortalBackgroundCopy.copy(encoder, color.texture(), scratch.background().texture(),
        region.x(), region.y(), region.width(), region.height());
    try (var pass = ShotLightPass.composite(encoder, color)) {
      ShotLightPass.bindComposite(pass, color.texture().getFormat());
      pass.enableScissor(region.x(), region.y(), region.width(), region.height());
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      pass.setUniform("Background", scratch.background(), sampler);
      pass.setUniform("Light", scratch.light(), sampler);
      pass.draw(3, 1, 0, 0);
    }
  }

  @Override
  public void finishExecute(FeatureFrameContext context) {
    groups.clear();
    oitGroups.clear();
  }

  private record Batch(PreparedRenderType material, StagedVertexBuffer.Draw geometry) {}

  private record Draw(PreparedRenderType material, StagedVertexBuffer.ExecuteInfo geometry) {}

  private record Group(ParticleScreenBounds bounds, List<Batch> batches) {}

  private record OitGroup(PortalScreenRegion area, List<Draw> particles) {}

  private static final class BoundsTracker extends ParticleScreenBounds.Tracker {
    @Override
    public VertexConsumer setUv3(float u, float v) {
      delegate.setUv3(u, v);
      return this;
    }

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
