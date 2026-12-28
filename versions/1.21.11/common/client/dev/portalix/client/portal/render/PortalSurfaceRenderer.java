package dev.portalix.client.portal.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.minecraft.LegacyRenderAccess;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.particle.PortalParticleMesh;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.scene.PortalOcclusionHistory;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.PortalDraw;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.client.render.PortalTextures;
import dev.portalix.item.PortalGunVariant;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class PortalSurfaceRenderer {
  private static final RenderPipeline PIPELINE =
      surfacePipeline("portal").build();
  private static final RenderPipeline TEMPORAL_PIPELINE =
      surfacePipeline("portal_temporal")
          .withShaderDefine("PORTALIX_TEMPORAL")
          .withSampler("PortalSceneDepth")
          .withSampler("PortalHistoryDepth")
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
    if (IrisShaders.active()) return;
    var main = Minecraft.getInstance().getMainRenderTarget();
    var colorFormat = main.getColorTexture().getFormat();
    var dummyTexture = device.createTexture("Portal warmup sampler",
        GpuTexture.USAGE_TEXTURE_BINDING, colorFormat, 1, 1, 1, 1);
    var dummyView = device.createTextureView(dummyTexture);
    var colorTexture = device.createTexture("Portal warmup color",
        GpuTexture.USAGE_RENDER_ATTACHMENT, colorFormat, 1, 1, 1, 1);
    var colorView = device.createTextureView(colorTexture);
    var depthTexture = device.createTexture("Portal warmup depth",
        GpuTexture.USAGE_RENDER_ATTACHMENT, main.getDepthTexture().getFormat(), 1, 1, 1, 1);
    var depthView = device.createTextureView(depthTexture);
    try (var triangleStorage = new ByteBufferBuilder(128);
        var quadStorage = new ByteBufferBuilder(128)) {
      var triangleBuilder = new BufferBuilder(triangleStorage, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
      for (int i = 0; i < 3; i++) triangleBuilder.addVertex(0, 0, 0).setColor(0).setUv(0, 0);
      try (var triangleMesh = triangleBuilder.buildOrThrow()) {
        var quadBuilder = new BufferBuilder(quadStorage, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 4; i++) quadBuilder.addVertex(0, 0, 0).setColor(0).setUv(0, 0);
        try (var quadMesh = quadBuilder.buildOrThrow()) {
          var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
          var transform = RenderSystem.getDynamicUniforms().writeTransform(
              new Matrix4f(), new Vector4f(1), new Vector3f(), new Matrix4f());
          var scissor = new com.mojang.blaze3d.systems.ScissorState();
          var sampler0 = new PortalDraw.Texture("Sampler0", dummyView, sampler);
          var sampler1 = new PortalDraw.Texture("Sampler1", dummyView, sampler);
          var sampler2 = new PortalDraw.Texture("Sampler2", dummyView, sampler);
          var scene = new PortalDraw.Texture("PortalScene", dummyView, sampler);
          var history = new PortalDraw.Texture("PortalHistory", dummyView, sampler);
          // Both meshes share POSITION_TEX_COLOR's immediate vertex buffer, so draw before uploading the next.
          var triangleGeometry = PortalDraw.upload(triangleMesh);
          try (var pass = new PortalDraw(PIPELINE, OutputTarget.MAIN_TARGET, transform, scissor,
              List.of(sampler0, sampler1, sampler2, scene, history)).begin(colorView, depthView)) {
            triangleGeometry.draw(pass);
          }
          var quadGeometry = PortalDraw.upload(quadMesh);
          for (var draw : List.of(
              new PortalDraw(REFRACTION, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0, sampler1)),
              new PortalDraw(TRANSLUCENT_PARTICLES, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0)),
              new PortalDraw(TINTED_PARTICLES, OutputTarget.MAIN_TARGET, transform, scissor,
                  List.of(sampler0, sampler1)))) {
            try (var pass = draw.begin(colorView, depthView)) {
              quadGeometry.draw(pass);
            }
          }
        }
      }
    } finally {
      depthView.close();
      depthTexture.close();
      colorView.close();
      colorTexture.close();
      dummyView.close();
      dummyTexture.close();
    }
  }

  private static RenderPipeline.Builder portalPipeline(String name, RenderPipeline.Builder builder) {
    return builder
        .withLocation(PortalixMod.id("pipeline/" + name))
        .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLES)
        .withVertexShader(PortalixMod.id("core/portal"))
        .withFragmentShader(PortalixMod.id("core/portal"))
        .withCull(false);
  }

  private static RenderPipeline.Builder surfacePipeline(String name) {
    return LegacyRenderAccess.translucent(
        portalPipeline(name, RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET))
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("PortalScene")
            .withSampler("PortalHistory"));
  }

  private static RenderPipeline.Builder handSurfacePipeline(String name) {
    return surfacePipeline(name)
        .withShaderDefine("PORTALIX_IRIS_HAND")
        .withSampler("PortalWorldDepth")
        .withSampler("PortalHandDepth");
  }

  private static final PortalSurfaceRenderer INSTANCE = new PortalSurfaceRenderer();
  private static final PortalRenderQueue.Feature<Submit> FEATURE = new PortalRenderQueue.Feature<>(INSTANCE::draw);

  private final Map<GpuTexture, Background> backgrounds = new IdentityHashMap<>();
  private final Map<Object, ParticleGeometry> particleGeometry = new IdentityHashMap<>();
  private final List<GpuBuffer> particleBuffers = new ArrayList<>();
  private final ByteBufferBuilder geometryStorage = new ByteBufferBuilder(4096);

  private PortalSurfaceRenderer() {}

  public static void clearResources() {
    PortalTemporalTransforms.close();
    if (ShaderBackend.INSTANCE != null) ShaderBackend.INSTANCE.clearComposite();
    IrisEffectTarget.clear();
    LinearParticleRenderer.clearResources();
    INSTANCE.releaseBackgrounds();
    INSTANCE.particleGeometry.values().forEach(ParticleGeometry::close);
    INSTANCE.particleGeometry.clear();
    INSTANCE.particleBuffers.forEach(GpuBuffer::close);
    INSTANCE.particleBuffers.clear();
  }

  public static void endFrame() {
    PortalTemporalTransforms.endFrame();
    IrisEffectTarget.endFrame();
    LinearParticleRenderer.endFrame();
    INSTANCE.backgrounds.entrySet().removeIf(entry -> {
      if (!entry.getKey().isClosed()) return false;
      entry.getValue().close();
      return true;
    });
    INSTANCE.particleGeometry.values().removeIf(geometry -> {
      if (geometry.used) {
        geometry.used = false;
        return false;
      }
      geometry.close();
      return true;
    });
  }

  private void releaseBackgrounds() {
    for (Background background : backgrounds.values()) background.close();
    backgrounds.clear();
  }

  private record PreparedDraw(PortalDraw pass, Consumer<VertexConsumer> geometry,
      List<String> backgroundSamplers, PortalParticleMesh.Batch particles, PortalOcclusionHistory.Query query) {}

  private final class ParticleGeometry implements AutoCloseable {
    GpuBuffer vertices;
    PortalParticleMesh.Batch uploaded;
    int indexCount;
    boolean used;

    void draw(PortalParticleMesh.Batch batch, ByteBufferBuilder storage, PortalDraw type) {
      used = true;
      if (uploaded != batch) {
        var builder =
            new BufferBuilder(
                storage, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        batch.write(builder);
        try (var mesh = builder.buildOrThrow()) {
          int size = mesh.vertexBuffer().remaining();
          if (vertices == null || vertices.size() < size) {
            if (vertices != null) particleBuffers.add(vertices);
            vertices = acquireParticleBuffer(size);
          }
          RenderSystem.getDevice().createCommandEncoder()
              .writeToBuffer(vertices.slice(0, size), mesh.vertexBuffer());
          indexCount = mesh.drawState().indexCount();
        }
        uploaded = batch;
      }
      var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
      type.draw(new PortalDraw.Geometry(vertices, indices.getBuffer(indexCount), indices.type(), indexCount));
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
    final GpuTexture texture;
    final GpuTextureView view;

    Background(GpuTextureView source) {
      texture = PortalTextures.allocateLike("Portal refraction",
          GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source);
      view = RenderSystem.getDevice().createTextureView(texture);
    }

    @Override
    public void close() {
      view.close();
      texture.close();
    }
  }

  private static final RenderPipeline REFRACTION =
      LegacyRenderAccess.translucent(
          RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
              .withLocation(PortalixMod.id("pipeline/portal_close_refraction"))
              .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
              .withVertexShader(PortalixMod.id("core/portal_particle"))
              .withFragmentShader(PortalixMod.id("core/portal_particle_refract"))
              .withSampler("Sampler1")
              .withCull(false)).build();
  private static final RenderPipeline TRANSLUCENT_PARTICLES =
      LegacyRenderAccess.translucent(
          RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
              .withLocation(PortalixMod.id("pipeline/portal_translucent_particles"))
              .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
              .withVertexShader(PortalixMod.id("core/portal_particle"))
              .withFragmentShader(PortalixMod.id("core/portal_particle"))
              .withCull(false)).build();
  private static final RenderPipeline TINTED_PARTICLES =
      LegacyRenderAccess.translucent(
          RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
              .withLocation(PortalixMod.id("pipeline/portal_tinted_particles"))
              .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
              .withVertexShader(PortalixMod.id("core/portal_particle"))
              .withFragmentShader(PortalixMod.id("core/portal_particle"))
              .withSampler("Sampler1")
              .withShaderDefine("PORTALIX_TINTED_PARTICLE")
              .withCull(false)).build();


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
      implements PortalRenderQueue.Submission {
    @Override
    public void enqueue(PortalRenderQueue queue, Phase phase) {
      queue.add(phase, FEATURE, this);
    }
  }

  private void draw(List<Submit> submits) {
    if (IrisShaders.shadowPass()) return;

    var client = Minecraft.getInstance();
    var target = client.getMainRenderTarget();
    int width = target.width;
    int height = target.height;
    PortalScreenRegion backgroundRegion = null;
    boolean bundledShaders = ModResourceReload.bundledPortalShaders();
    boolean shaderPack = IrisShaders.active();
    var surfaces = new PortalSurfaceMesh();
    Matrix4f viewProjection = null;
    List<PreparedDraw> draws = new ArrayList<>(submits.size());
    for (var submit : submits) {
      var endpoint = submit.endpoint;
      var basis = surfaces.basis(endpoint);
      List<PortalSurfaceMesh.Vertex> mesh = List.of();
      if (submit.surface && submit.open > 0) {
        if (viewProjection == null)
          viewProjection =
              PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrix());
        mesh = surfaces.mesh(endpoint, submit.camera, viewProjection);
      }
      var color =
          client
              .getTextureManager()
              .getTexture(
                  PortalixMod.id(
                      "textures/portals/models/portals/portal-"
                          + (submit.orange ? "orange" : "blue")
                          + "-color.png"));
      boolean tintedRim = submit.variant.usesTintedRim();
      if (mesh.size() >= 3) {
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
            client
                .getTextureManager()
                .getTexture(
                    PortalixMod.id("textures/portals/models/portals/noise-blur-256x256.png"));
        int rgb = tintedRim ? submit.variant.rimColor(submit.orange) : 0;
        var depthTextures = shaderPack ? ShaderBackend.INSTANCE.portalDepthTextures() : null;
        var pipeline = shaderPack ? IRIS_VIEW_PIPELINE : PIPELINE;
        if (depthTextures != null) pipeline = IRIS_HAND_PIPELINE;
        var textures = new ArrayList<PortalDraw.Texture>();
        textures.add(new PortalDraw.Texture("Sampler1", noise.getTextureView(),
            RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)));
        textures.add(new PortalDraw.Texture("Sampler2", color.getTextureView(), color.getSampler()));
        boolean sampleScene = scene != null && scene.target() != null;
        if (sampleScene) {
          var history = scene.previous() == null ? scene.target() : scene.previous();
          textures.add(new PortalDraw.Texture("PortalHistory", history.getColorTextureView(),
              RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
          textures.add(new PortalDraw.Texture("PortalScene", scene.target().getColorTextureView(),
              RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
        }
        if (depthTextures != null) {
          textures.add(new PortalDraw.Texture("PortalWorldDepth", depthTextures.world().textureView(), depthTextures.world().sampler()));
          textures.add(new PortalDraw.Texture("PortalHandDepth", depthTextures.hand().textureView(), depthTextures.hand().sampler()));
        }
        var view = RenderSystem.getModelViewMatrix();
        var tint = PortalSurfaceMesh.surfaceColor(endpoint, submit.camera, rgb);
        var offset = new Vector3f(submit.open, staticAmount, submit.time);
        var texture = PortalSurfaceMesh.surfaceTextureTransform(
            basis, scene == null ? null : scene.uvTransform(),
            scene == null ? 0 : scene.phase(), tintedRim, MinecraftRenderAccess.zeroToOneDepth());
        var reprojection = scene == null ? null : scene.reprojection();
        if (reprojection != null) {
          pipeline = TEMPORAL_PIPELINE;
          var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
          textures.add(new PortalDraw.Texture("PortalSceneDepth", scene.target().getDepthTextureView(), nearest));
          textures.add(new PortalDraw.Texture("PortalHistoryDepth", scene.previous().getDepthTextureView(), nearest));
        }
        var surface =
            new PortalDraw(
                pipeline,
                OutputTarget.MAIN_TARGET,
                reprojection == null
                    ? RenderSystem.getDynamicUniforms().writeTransform(view, tint, offset, texture)
                    : PortalTemporalTransforms.upload(view, tint, offset, texture, reprojection),
                PortalDraw.scissor(),
                textures);
        var polygon = mesh;
        Consumer<VertexConsumer> geometry = vertices -> PortalSurfaceMesh.write(polygon, vertices);
        var backgroundSamplers = !sampleScene
            ? List.of("Sampler0", "PortalScene", "PortalHistory") : List.of("Sampler0");
        draws.add(new PreparedDraw(surface, geometry, backgroundSamplers, null, PortalOcclusionHistory.query(endpoint)));
      }
      if (submit.particles.isEmpty()) continue;
      Vec3 plane = endpoint.center().subtract(submit.camera);
      Vec3 center = plane.add(endpoint.normal().scale(PortalSurfaceMesh.NORMAL_OFFSET));
      var batches = submit.particles;
      if (ModResourceReload.bundledPortalParticleTransform()) {
        if (viewProjection == null)
          viewProjection = PortalSceneManager.surfaceProjection().mul(RenderSystem.getModelViewMatrix());
        batches = surfaces.visibleParticles(batches, viewProjection, basis, center, submit.open);
        if (batches.isEmpty()) continue;
      }
      var transform =
          RenderSystem.getDynamicUniforms()
              .writeTransform(
                  RenderSystem.getModelViewMatrix(),
                  new Vector4f(1),
                  new Vector3f((float) center.x, (float) center.y, (float) center.z),
                  PortalSurfaceMesh.particleTextureTransform(
                      basis, plane, submit.open, submit.active, tintedRim, MinecraftRenderAccess.zeroToOneDepth()));
      for (var batch : batches) {
        var texture = client.getTextureManager().getTexture(batch.texture().id());
        List<PortalDraw.Texture> bindings = new ArrayList<>();
        bindings.add(
            new PortalDraw.Texture(
                "Sampler0", texture.getTextureView(), texture.getSampler()));
        if (batch.additive() && !batch.refract())
          bindings.add(new PortalDraw.Texture("Sampler1", color.getTextureView(), color.getSampler()));
        if (batch.refract()) backgroundRegion = PortalScreenRegion.full(width, height);
        RenderPipeline particlePipeline;
        if (batch.refract()) particlePipeline = REFRACTION;
        else particlePipeline = batch.additive() ? TINTED_PARTICLES : TRANSLUCENT_PARTICLES;
        var particles =
            new PortalDraw(
                particlePipeline,
                OutputTarget.MAIN_TARGET,
                transform,
                PortalDraw.scissor(),
                bindings);
        draws.add(new PreparedDraw(particles, batch::write,
            batch.refract() ? List.of("Sampler1") : List.of(), batch, null));
      }
    }
    if (draws.isEmpty()) return;

    var region = backgroundRegion;
    if (IrisShaders.active()) IrisEffectTarget.deferDraw(() -> executeSurfaces(draws, region, width, height));
    else executeSurfaces(draws, region, width, height);
  }

  private PortalDraw.Geometry upload(RenderPipeline pipeline, Consumer<VertexConsumer> vertices) {
    var builder = new BufferBuilder(geometryStorage, pipeline.getVertexFormatMode(), pipeline.getVertexFormat());
    vertices.accept(builder);
    try (var mesh = builder.buildOrThrow()) {
      return PortalDraw.upload(mesh);
    }
  }

  @SuppressWarnings("try")
  private void executeSurfaces(List<PreparedDraw> draws, PortalScreenRegion region,
      int width, int height) {
    try (var scissor = PortalDraw.preserveScissor(); var ignored = IrisEffectTarget.begin()) {
      var target = OutputTarget.MAIN_TARGET.getRenderTarget();
      var color = RenderSystem.outputColorTextureOverride;
      if (color == null) color = target.getColorTextureView();
      var depth = RenderSystem.outputDepthTextureOverride;
      if (depth == null) depth = target.getDepthTextureView();

      Background background = null;
      if (draws.stream().anyMatch(draw -> !draw.backgroundSamplers.isEmpty())) {
        var source = color;
        background = backgrounds.computeIfAbsent(source.texture(), unused -> new Background(source));
        if (region != null) {
          if (source.getWidth(0) != width || source.getHeight(0) != height) {
            region = PortalScreenRegion.full(source.getWidth(0), source.getHeight(0));
          }
          PortalBackgroundCopy.copy(RenderSystem.getDevice().createCommandEncoder(),
              source.texture(), background.texture, region.x(), region.y(), region.width(), region.height());
        }
      }

      for (var draw : draws) {
        var pass = draw.pass;
        if (!draw.backgroundSamplers.isEmpty()) {
          var textures = new ArrayList<>(pass.textures());
          var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
          for (String name : draw.backgroundSamplers)
            textures.add(new PortalDraw.Texture(name, background.view, sampler));
          pass = new PortalDraw(pass.pipeline(), pass.outputTarget(), pass.dynamicTransforms(),
              pass.scissorState(), textures);
        }
        if (draw.particles != null && draw.particles.persistentKey() != null) {
          particleGeometry.computeIfAbsent(draw.particles.persistentKey(), unused -> new ParticleGeometry())
              .draw(draw.particles, geometryStorage, pass);
          continue;
        }

        try (var samples = draw.query == null ? null : draw.query.begin()) {
          pass.draw(upload(pass.pipeline(), draw.geometry));
        }
      }
    }
  }
}
