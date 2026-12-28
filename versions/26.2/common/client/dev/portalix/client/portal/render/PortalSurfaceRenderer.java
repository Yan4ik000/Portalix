package dev.portalix.client.portal.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.particle.PortalParticleMesh;
import dev.portalix.client.portal.scene.PortalOcclusionHistory;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.PortalGunVariant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class PortalSurfaceRenderer implements FeatureRenderer<PortalSurfaceRenderer.Submit> {
  public static final FeatureRendererType<Submit> TYPE =
      FeatureRendererType.create("portalix_portal");
  private static final RenderPipeline PIPELINE =
      surfacePipeline("portal").build();
  private static final RenderPipeline TEMPORAL_PIPELINE =
      surfacePipeline("portal_temporal")
          .withShaderDefine("PORTALIX_TEMPORAL")
          .withBindGroupLayout(BindGroupLayout.builder()
              .withSampler("PortalSceneDepth")
              .withSampler("PortalHistoryDepth")
              .build())
          .build();
  private static final RenderPipeline IRIS_VIEW_PIPELINE =
      surfacePipeline("portal_iris_view").withShaderDefine("PORTALIX_IRIS_VIEW").build();
  private static final RenderPipeline IRIS_HAND_PIPELINE =
      handSurfacePipeline("portal_iris_hand").build();

  public static void registerPipelines(Consumer<RenderPipeline> register) {
    register.accept(PIPELINE);
    register.accept(TEMPORAL_PIPELINE);
    register.accept(IRIS_VIEW_PIPELINE);
    register.accept(IRIS_HAND_PIPELINE);
    register.accept(REFRACTION);
    register.accept(TRANSLUCENT_PARTICLES);
    register.accept(TINTED_PARTICLES);
    register.accept(PortalMarkerPass.PIPELINE);
  }

  public static void warmupPipelines() {
    var device = RenderSystem.getDevice();
    device.precompilePipeline(PIPELINE);
    device.precompilePipeline(TEMPORAL_PIPELINE);
    device.precompilePipeline(PortalMarkerPass.PIPELINE);
    device.precompilePipeline(REFRACTION);
    device.precompilePipeline(TRANSLUCENT_PARTICLES);
    device.precompilePipeline(TINTED_PARTICLES);
    // The hidden portal views have their own targets. Reserve the full-size
    // refraction texture too, before Vulkan needs it on the first shot.
    if (!MinecraftRenderAccess.openGl()) {
      for (var renderer : INSTANCES) renderer.prepareBackground();
    }
    if (IrisShaders.active()) return;
    var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var dummyTexture = device.createTexture("Portal warmup sampler",
        GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
    var dummyView = device.createTextureView(dummyTexture);
    var target = new TextureTarget("Portal warmup", 1, 1, true, main.getColorTexture().getFormat());
    var previousColor = RenderSystem.outputColorTextureOverride;
    var previousDepth = RenderSystem.outputDepthTextureOverride;
    try (var triangleStorage = new ByteBufferBuilder(128);
        var quadStorage = new ByteBufferBuilder(128)) {
      var triangleBuilder = new BufferBuilder(triangleStorage, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
      for (int i = 0; i < 3; i++) triangleBuilder.addVertex(0, 0, 0).setColor(0).setUv(0, 0);
      try (var triangleMesh = triangleBuilder.buildOrThrow()) {
        var quadBuilder = new BufferBuilder(quadStorage, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 4; i++) quadBuilder.addVertex(0, 0, 0).setColor(0).setUv(0, 0);
        try (var quadMesh = quadBuilder.buildOrThrow();
            var triangleVertices = device.createBuffer(() -> "Portal warmup triangles",
                GpuBuffer.USAGE_VERTEX, triangleMesh.vertexBuffer());
            var quadVertices = device.createBuffer(() -> "Portal warmup quads",
                GpuBuffer.USAGE_VERTEX, quadMesh.vertexBuffer())) {
          var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
          var transform = RenderSystem.getDynamicUniforms().writeTransform(
              new Matrix4f(), new Vector4f(1), new Vector3f(), new Matrix4f());
          var scissor = new com.mojang.blaze3d.systems.ScissorState();
          var triangleIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.TRIANGLES);
          var quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
          var sampler0 = new PreparedRenderType.Texture("Sampler0", dummyView, sampler);
          var sampler1 = new PreparedRenderType.Texture("Sampler1", dummyView, sampler);
          var sampler2 = new PreparedRenderType.Texture("Sampler2", dummyView, sampler);
          var scene = new PreparedRenderType.Texture("PortalScene", dummyView, sampler);
          var history = new PreparedRenderType.Texture("PortalHistory", dummyView, sampler);
          RenderSystem.outputColorTextureOverride = target.getColorTextureView();
          RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
          new PreparedRenderType(PIPELINE, OutputTarget.MAIN_TARGET, transform, scissor,
              List.of(sampler0, sampler1, sampler2, scene, history))
              .drawFromBuffer(triangleVertices, triangleIndices.getBuffer(3), triangleIndices.type(), 0, 0, 3);
          for (var type : List.of(
              new PreparedRenderType(REFRACTION, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0, sampler1)),
              new PreparedRenderType(TRANSLUCENT_PARTICLES, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0)),
              new PreparedRenderType(TINTED_PARTICLES, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0, sampler1)))) {
            type.drawFromBuffer(quadVertices, quadIndices.getBuffer(6), quadIndices.type(), 0, 0, 6);
          }
        }
      }
    } finally {
      RenderSystem.outputColorTextureOverride = previousColor;
      RenderSystem.outputDepthTextureOverride = previousDepth;
      target.destroyBuffers();
      dummyView.close();
      dummyTexture.close();
    }
  }

  private static RenderPipeline.Builder portalPipeline(String name, RenderPipeline.Builder builder) {
    return builder
        .withLocation(PortalixMod.id("pipeline/" + name))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withVertexShader(PortalixMod.id("core/portal"))
        .withFragmentShader(PortalixMod.id("core/portal"))
        .withCull(false)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
  }

  private static RenderPipeline.Builder surfacePipeline(String name) {
    return portalPipeline(name, RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
        .withBindGroupLayout(BindGroupLayout.builder()
            .withSampler("PortalScene")
            .withSampler("PortalHistory")
            .build())
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
  }

  private static RenderPipeline.Builder handSurfacePipeline(String name) {
    return surfacePipeline(name)
        .withShaderDefine("PORTALIX_IRIS_HAND")
        .withBindGroupLayout(
            BindGroupLayout.builder()
                .withSampler("PortalWorldDepth")
                .withSampler("PortalHandDepth")
                .build());
  }

  private final Map<RenderTarget, Background> backgrounds = new IdentityHashMap<>();
  private final Map<Object, ParticleGeometry> particleGeometry = new IdentityHashMap<>();
  private final List<GpuBuffer> particleBuffers = new ArrayList<>();
  private final ByteBufferBuilder particleStorage = new ByteBufferBuilder(4096);
  private static final Set<PortalSurfaceRenderer> INSTANCES =
      Collections.newSetFromMap(new WeakHashMap<>());

  public PortalSurfaceRenderer() {
    INSTANCES.add(this);
  }

  public static void clearResources() {
    PortalTemporalTransforms.close();
    if (ShaderBackend.INSTANCE != null) ShaderBackend.INSTANCE.clearComposite();
    IrisEffectTarget.clear();
    for (PortalSurfaceRenderer renderer : INSTANCES) {
      renderer.releaseBackgrounds();
      renderer.particleGeometry.values().forEach(ParticleGeometry::close);
      renderer.particleGeometry.clear();
      renderer.particleBuffers.forEach(GpuBuffer::close);
      renderer.particleBuffers.clear();
    }
  }

  public static void endFrame() {
    PortalTemporalTransforms.endFrame();
    IrisEffectTarget.endFrame();
    for (PortalSurfaceRenderer renderer : INSTANCES) {
      renderer
          .backgrounds
          .entrySet()
          .removeIf(
              entry -> {
                if (entry.getKey().getColorTexture() == entry.getValue().source) return false;
                entry.getValue().close();
                return true;
              });
      renderer
          .particleGeometry
          .values()
          .removeIf(
              geometry -> {
                if (geometry.used) {
                  geometry.used = false;
                  return false;
                }
                geometry.close();
                return true;
              });
    }
  }

  private void releaseBackgrounds() {
    for (Background background : backgrounds.values()) background.close();
    backgrounds.clear();
  }

  private record PreparedDraw(
      PreparedRenderType renderType,
      StagedVertexBuffer.Draw geometry,
      PortalParticleMesh.Batch particles, PortalOcclusionHistory.Query query) {}

  private record PreparedGroup(
      List<PreparedDraw> draws, Background background, PortalScreenRegion backgroundRegion) {}

  private final class ParticleGeometry implements AutoCloseable {
    GpuBuffer vertices;
    PortalParticleMesh.Batch uploaded;
    int indexCount;
    boolean used;

    void draw(PortalParticleMesh.Batch batch, ByteBufferBuilder storage, PreparedRenderType type) {
      used = true;
      if (uploaded != batch) {
        var builder =
            new BufferBuilder(
                storage, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        batch.write(builder);
        try (var mesh = builder.buildOrThrow()) {
          int size = mesh.vertexBuffer().remaining();
          if (vertices == null || vertices.size() < size) {
            if (vertices != null) particleBuffers.add(vertices);
            vertices = acquireParticleBuffer(size);
          }
          var encoder = RenderSystem.getDevice().createCommandEncoder();
          var staging =
              encoder
                  .transientMemory()
                  .uploadStaging(mesh.vertexBuffer(), 4, GpuBuffer.USAGE_COPY_SRC);
          // Device copies are ordered after earlier draws, including uses by a retired effect.
          encoder.copyToBuffer(staging, vertices.slice(0, size));
          indexCount = mesh.drawState().indexCount();
        }
        uploaded = batch;
      }
      var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
      type.drawFromBuffer(
          vertices, indices.getBuffer(indexCount), indices.type(), 0, 0, indexCount);
    }

    @Override
    public void close() {
      if (vertices != null) {
        particleBuffers.add(vertices);
        vertices = null;
      }
    }
  }

  private GpuBuffer acquireParticleBuffer(int size) {
    int best = -1;
    for (int i = 0; i < particleBuffers.size(); i++) {
      long capacity = particleBuffers.get(i).size();
      if (capacity >= size && (best < 0 || capacity < particleBuffers.get(best).size())) best = i;
    }
    if (best >= 0) return particleBuffers.remove(best);
    return RenderSystem.getDevice()
        .createBuffer(
            () -> "Portal particle geometry",
            GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
            Mth.smallestEncompassingPowerOfTwo(size));
  }

  private static final class Background implements AutoCloseable {
    final GpuTexture source;
    final GpuTexture texture;
    final GpuTextureView view;

    Background(GpuTexture source) {
      this.source = source;
      texture =
          RenderSystem.getDevice()
              .createTexture(
                  "Portal refraction",
                  GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                  source.getFormat(),
                  source.getWidth(0),
                  source.getHeight(0),
                  1,
                  1);
      view = RenderSystem.getDevice().createTextureView(texture);
    }

    @Override
    public void close() {
      view.close();
      texture.close();
    }
  }

  private final List<PreparedGroup> groups = new ArrayList<>();
  private static final RenderPipeline REFRACTION =
      RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
          .withLocation(PortalixMod.id("pipeline/portal_close_refraction"))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id("core/portal_particle_refract"))
          .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
          .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
          .withCull(false)
          .build();
  private static final RenderPipeline TRANSLUCENT_PARTICLES =
      RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
          .withLocation(PortalixMod.id("pipeline/portal_translucent_particles"))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id("core/portal_particle"))
          .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
          .withCull(false)
          .build();
  private static final RenderPipeline TINTED_PARTICLES =
      RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
          .withLocation(PortalixMod.id("pipeline/portal_tinted_particles"))
          .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
          .withVertexShader(PortalixMod.id("core/portal_particle"))
          .withFragmentShader(PortalixMod.id("core/portal_particle"))
          .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
          .withShaderDefine("PORTALIX_TINTED_PARTICLE")
          .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
          .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
          .withCull(false)
          .build();


  public record Submit(
      PortalEndpoint endpoint,
      boolean orange,
      PortalGunVariant variant,
      float open,
      float staticAmount,
      float time,
      boolean surface,
      boolean active,
      Vec3 camera,
      List<PortalParticleMesh.Batch> particles)
      implements SubmitNode {
    @Override
    public FeatureRendererType<Submit> featureType() {
      return TYPE;
    }
  }

  @Override
  public void prepareGroup(FeatureFrameContext context, List<Submit> submits, boolean outline) {
    if (IrisShaders.shadowPass()) {
      groups.add(new PreparedGroup(List.of(), null, null));
      return;
    }
    Background background = null;
    PortalScreenRegion backgroundRegion = null;
    boolean bundledShaders = ModResourceReload.bundledPortalShaders();
    boolean shaderPack = IrisShaders.active();
    var surfaces = new PortalSurfaceMesh();
    Matrix4f viewProjection = null;
    StagedVertexBuffer staged = context.stagedVertexBuffer();
    List<PreparedDraw> draws = new ArrayList<>();
    for (var submit : submits) {
      var endpoint = submit.endpoint;
      var basis = surfaces.basis(endpoint);
      List<PortalSurfaceMesh.Vertex> mesh = List.of();
      if (submit.surface && submit.open > 0) {
        if (viewProjection == null)
          viewProjection =
              PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrixCopy());
        mesh = surfaces.mesh(endpoint, submit.camera, viewProjection);
      }
      var color =
          context
              .textureManager()
              .getTexture(
                  PortalixMod.id(
                      "textures/portals/models/portals/portal-"
                          + (submit.orange ? "orange" : "blue")
                          + "-color.png"));
      boolean tintedRim = submit.variant.usesTintedRim();
      if (mesh.size() >= 3) {
        if (background == null) background = prepareBackground();
        int width = background.texture.getWidth(0), height = background.texture.getHeight(0);
        var region = bundledShaders
            ? PortalScreenRegion.project(mesh, viewProjection, width, height)
            : PortalScreenRegion.full(width, height);
        var scene = PortalSceneManager.portalImage(endpoint);
        float staticAmount = PortalSceneManager.unlinkedOpacity(endpoint, scene, submit.staticAmount);
        if (!bundledShaders) {
          backgroundRegion = region;
        } else if (staticAmount > 0 || !PortalSurfaceMesh.insideAperture(mesh, submit.open)) {
          var samples = submit.open < 1
              ? region.openingRefraction(mesh, viewProjection, basis, submit.open, width, height)
              : region;
          backgroundRegion = samples.union(backgroundRegion);
        }
        var noise =
            context
                .textureManager()
                .getTexture(
                    PortalixMod.id("textures/portals/models/portals/noise-blur-256x256.png"));
        int rgb = tintedRim ? submit.variant.rimColor(submit.orange) : 0;
        var depthTextures = shaderPack ? ShaderBackend.INSTANCE.portalDepthTextures() : null;
        var pipeline = shaderPack ? IRIS_VIEW_PIPELINE : PIPELINE;
        if (depthTextures != null) pipeline = IRIS_HAND_PIPELINE;
        var textures =
            new ArrayList<>(
                List.of(
                    new PreparedRenderType.Texture(
                        "Sampler0",
                        background.view,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                    new PreparedRenderType.Texture(
                        "Sampler1",
                        noise.getTextureView(),
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)),
                    new PreparedRenderType.Texture(
                        "Sampler2", color.getTextureView(), color.getSampler()),
                    new PreparedRenderType.Texture(
                        "PortalScene",
                        scene == null || scene.target() == null ? background.view : scene.target().getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                    new PreparedRenderType.Texture(
                        "PortalHistory",
                        scene == null || scene.previous() == null
                            ? background.view : scene.previous().getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))));
        if (depthTextures != null)
          Collections.addAll(textures, depthTextures.world(), depthTextures.hand());
        var view = RenderSystem.getModelViewMatrixCopy();
        var tint = PortalSurfaceMesh.surfaceColor(endpoint, submit.camera, rgb);
        var offset = new Vector3f(submit.open, staticAmount, submit.time);
        var texture = PortalSurfaceMesh.surfaceTextureTransform(
            basis, scene == null ? null : scene.uvTransform(),
            scene == null ? 0 : scene.phase(), tintedRim, MinecraftRenderAccess.zeroToOneDepth());
        var reprojection = scene == null ? null : scene.reprojection();
        if (reprojection != null) {
          pipeline = TEMPORAL_PIPELINE;
          var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
          textures.add(new PreparedRenderType.Texture("PortalSceneDepth", scene.target().getDepthTextureView(), nearest));
          textures.add(new PreparedRenderType.Texture("PortalHistoryDepth", scene.previous().getDepthTextureView(), nearest));
        }
        var surface =
            new PreparedRenderType(
                pipeline,
                OutputTarget.MAIN_TARGET,
                reprojection == null
                    ? RenderSystem.getDynamicUniforms().writeTransform(view, tint, offset, texture)
                    : PortalTemporalTransforms.upload(view, tint, offset, texture, reprojection),
                new com.mojang.blaze3d.systems.ScissorState(
                    RenderSystem.getScissorStateForRenderTypeDraws()),
                textures);
        var geometry =
            staged.appendDraw(DefaultVertexFormat.POSITION_TEX_COLOR, PrimitiveTopology.TRIANGLES);
        PortalSurfaceMesh.write(mesh, staged.getVertexBuilder(geometry));
        draws.add(new PreparedDraw(surface, geometry, null, PortalOcclusionHistory.query(endpoint)));
      }
      if (submit.particles.isEmpty()) continue;
      Vec3 plane = endpoint.center().subtract(submit.camera);
      Vec3 center = plane.add(endpoint.normal().scale(PortalSurfaceMesh.NORMAL_OFFSET));
      var batches = submit.particles;
      if (ModResourceReload.bundledPortalParticleTransform()) {
        if (viewProjection == null)
          viewProjection = PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrixCopy());
        batches = surfaces.visibleParticles(batches, viewProjection, basis, center, submit.open);
        if (batches.isEmpty()) continue;
      }
      var transform =
          RenderSystem.getDynamicUniforms()
              .writeTransform(
                  RenderSystem.getModelViewMatrixCopy(),
                  new Vector4f(1),
                  new Vector3f((float) center.x, (float) center.y, (float) center.z),
                  PortalSurfaceMesh.particleTextureTransform(
                      basis, plane, submit.open, submit.active, tintedRim, MinecraftRenderAccess.zeroToOneDepth()));
      for (var batch : batches) {
        var texture = context.textureManager().getTexture(batch.texture().id());
        List<PreparedRenderType.Texture> bindings = new ArrayList<>();
        bindings.add(
            new PreparedRenderType.Texture(
                "Sampler0", texture.getTextureView(), texture.getSampler()));
        if (batch.additive() && !batch.refract())
          bindings.add(new PreparedRenderType.Texture("Sampler1", color.getTextureView(), color.getSampler()));
        if (batch.refract()) {
          if (background == null) background = prepareBackground();
          backgroundRegion =
              PortalScreenRegion.full(background.texture.getWidth(0), background.texture.getHeight(0));
          bindings.add(
              new PreparedRenderType.Texture(
                  "Sampler1",
                  background.view,
                  RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
        }
        RenderPipeline particlePipeline;
        if (batch.refract()) particlePipeline = REFRACTION;
        else particlePipeline = batch.additive() ? TINTED_PARTICLES : TRANSLUCENT_PARTICLES;
        var particles =
            new PreparedRenderType(
                particlePipeline,
                OutputTarget.MAIN_TARGET,
                transform,
                new com.mojang.blaze3d.systems.ScissorState(
                    RenderSystem.getScissorStateForRenderTypeDraws()),
                bindings);
        if (batch.persistentKey() != null) {
          draws.add(new PreparedDraw(particles, null, batch, null));
        } else {
          var geometry =
              staged.appendDraw(DefaultVertexFormat.POSITION_TEX_COLOR, PrimitiveTopology.QUADS);
          batch.write(staged.getVertexBuilder(geometry));
          draws.add(new PreparedDraw(particles, geometry, null, null));
        }
      }
    }
    groups.add(new PreparedGroup(draws, background, backgroundRegion));
  }

  private Background prepareBackground() {
    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var source = target.getColorTexture();
    var background = backgrounds.get(target);
    if (background == null || background.source != source) {
      if (background != null) background.close();
      background = new Background(source);
      backgrounds.put(target, background);
    }
    return background;
  }

  @Override
  public void executeGroup(
      FeatureFrameContext context, int groupIndex, List<Submit> submits, boolean outline) {
    if (IrisShaders.shadowPass()) return;
    var group = groups.get(groupIndex);
    if (group.draws.isEmpty()) return;
    var draws = new ArrayList<SurfaceDraw>(group.draws.size());
    for (var draw : group.draws) {
      var geometry =
          draw.particles == null
              ? context.stagedVertexBuffer().getExecuteInfo(draw.geometry)
              : null;
      draws.add(new SurfaceDraw(draw.renderType, geometry, draw.particles, draw.query));
    }
    if (IrisShaders.active()) IrisEffectTarget.deferDraw(() -> executeSurfaces(group, draws));
    else executeSurfaces(group, draws);
  }

  private record SurfaceDraw(
      PreparedRenderType renderType,
      StagedVertexBuffer.ExecuteInfo geometry,
      PortalParticleMesh.Batch particles, PortalOcclusionHistory.Query query) {}

  @SuppressWarnings("try")
  private void executeSurfaces(PreparedGroup group, List<SurfaceDraw> draws) {
    try (var ignored = IrisEffectTarget.begin()) {
      drawSurfaces(group, draws);
    }
  }

  @SuppressWarnings("try")
  private void drawSurfaces(PreparedGroup group, List<SurfaceDraw> draws) {
    var background = group.background;
    if (group.backgroundRegion != null) {
      var color = RenderSystem.outputColorTextureOverride;
      var source = color == null ? background.source : color.texture();
      var region = group.backgroundRegion;
      if (source.getWidth(0) != background.texture.getWidth(0)
          || source.getHeight(0) != background.texture.getHeight(0))
        region = PortalScreenRegion.full(source.getWidth(0), source.getHeight(0));
      PortalBackgroundCopy.copy(RenderSystem.getDevice().createCommandEncoder(),
          source, background.texture, region.x(), region.y(), region.width(), region.height());
    }
    for (SurfaceDraw draw : draws) {
      if (draw.particles != null) {
        particleGeometry
            .computeIfAbsent(draw.particles.persistentKey(), ignored -> new ParticleGeometry())
            .draw(draw.particles, particleStorage, draw.renderType);
      } else if (draw.geometry != null) {
        try (var samples = draw.query == null ? null : draw.query.begin()) {
          draw.renderType.drawFromBuffer(draw.geometry);
        }
      }
    }
  }

  @Override
  public void finishExecute(FeatureFrameContext context) {
    groups.clear();
  }

  @Override
  public void close() {
    releaseBackgrounds();
    particleGeometry.values().forEach(ParticleGeometry::close);
    particleGeometry.clear();
    particleBuffers.forEach(GpuBuffer::close);
    particleBuffers.clear();
    particleStorage.close();
    groups.clear();
    INSTANCES.remove(this);
  }
}
