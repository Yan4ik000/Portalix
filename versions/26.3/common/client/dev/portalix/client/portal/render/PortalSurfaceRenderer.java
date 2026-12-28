package dev.portalix.client.portal.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.particle.PortalParticleMesh;
import dev.portalix.client.portal.scene.PortalOcclusionHistory;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.StagingUpload;
import dev.portalix.item.PortalGunVariant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class PortalSurfaceRenderer implements FeatureRenderer<PortalSurfaceRenderer.Submit> {
  public static final FeatureRendererType<Submit> TYPE =
      FeatureRendererType.create("portalix_portal");

  public static void warmupPipelines() {
    PortalSurfacePipelines.warmup();
    // The hidden portal views have their own targets. Reserve the full-size
    // refraction texture too, before Vulkan needs it on the first shot.
    if (!MinecraftRenderAccess.openGl()) {
      for (var renderer : INSTANCES) renderer.prepareBackground();
    }
    if (IrisShaders.active()) return;
    var client = Minecraft.getInstance();
    var main = client.gameRenderer.mainRenderTarget();
    var device = RenderSystem.getDevice();
    var dummyTexture = device.createTexture("Portal warmup sampler",
        GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
    var dummyView = device.createTextureView(dummyTexture);
    var target = new TextureTarget("Portal warmup", 1, 1,
        main.getColorTexture().getFormat(), main.getDepthTexture().getFormat());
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
          var triangleIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.TRIANGLES);
          var quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
          var triangleInfo = new StagedVertexBuffer.ExecuteInfo(
              triangleVertices, triangleIndices.getBuffer(3), triangleIndices.type(), 0, 0, 3, PrimitiveTopology.TRIANGLES);
          var quadInfo = new StagedVertexBuffer.ExecuteInfo(
              quadVertices, quadIndices.getBuffer(6), quadIndices.type(), 0, 0, 6, PrimitiveTopology.QUADS);
          var sampler0 = new PreparedRenderType.Texture("Sampler0", dummyView, sampler);
          var sampler1 = new PreparedRenderType.Texture("Sampler1", dummyView, sampler);
          var sampler2 = new PreparedRenderType.Texture("Sampler2", dummyView, sampler);
          var scene = new PreparedRenderType.Texture("PortalScene", dummyView, sampler);
          var history = new PreparedRenderType.Texture("PortalHistory", dummyView, sampler);
          var surface = PortalSurfacePipelines.surface(PortalSurfacePipelines.SURFACE, transform,
              List.of(sampler0, sampler1, sampler2, scene, history));
          var particles = List.of(
              PortalSurfacePipelines.particles(PortalSurfacePipelines.REFRACTION, false, transform, List.of(sampler0, sampler1)),
              PortalSurfacePipelines.particles(PortalSurfacePipelines.TRANSLUCENT_PARTICLES, false, transform, List.of(sampler0)),
              PortalSurfacePipelines.particles(PortalSurfacePipelines.TINTED_PARTICLES, false, transform, List.of(sampler0, sampler1)));
          try (var pass = PortalSurfacePipelines.begin("Portal pipeline warmup",
              target.getColorTextureView(), target.getDepthTextureView())) {
            surface.drawFromBuffer(triangleInfo, pass);
            for (var type : particles) type.drawFromBuffer(quadInfo, pass);
          }
        }
      }
    } finally {
      target.destroyBuffers();
      dummyView.close();
      dummyTexture.close();
    }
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
      List<PreparedDraw> draws, Background background, PortalScreenRegion backgroundRegion, boolean solid) {}

  private final class ParticleGeometry implements AutoCloseable {
    GpuBuffer vertices;
    PortalParticleMesh.Batch uploaded;
    int indexCount;
    boolean used;

    void update(PortalParticleMesh.Batch batch, ByteBufferBuilder storage) {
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
          // Device copies are ordered after earlier draws, including uses by a retired effect.
          StagingUpload.copy(RenderSystem.getDevice().createCommandEncoder(),
              vertices.slice(0, size), mesh.vertexBuffer());
          indexCount = mesh.drawState().indexCount();
        }
        uploaded = batch;
      }
    }

    StagedVertexBuffer.ExecuteInfo info() {
      var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
      return new StagedVertexBuffer.ExecuteInfo(
          vertices, indices.getBuffer(indexCount), indices.type(), 0, 0, indexCount, PrimitiveTopology.QUADS);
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
      groups.add(new PreparedGroup(List.of(), null, null, false));
      return;
    }
    Background background = null;
    PortalScreenRegion backgroundRegion = null;
    boolean bundledShaders = ModResourceReload.bundledPortalShaders();
    boolean shaderPack = IrisShaders.active();
    boolean oit = Minecraft.getInstance().gameRenderer.useImprovedTransparency();
    boolean nativeOit = oit && !shaderPack && ModResourceReload.bundledPortalRefraction();
    var surfaces = new PortalSurfaceMesh();
    Matrix4f viewProjection = null;
    StagedVertexBuffer staged = context.stagedVertexBuffer();
    List<PreparedDraw> draws = new ArrayList<>();
    boolean solid = false;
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
        solid = true;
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
        var pipeline = shaderPack ? PortalSurfacePipelines.IRIS_VIEW : PortalSurfacePipelines.SURFACE;
        if (depthTextures != null) pipeline = PortalSurfacePipelines.IRIS_HAND;
        var textures =
            new ArrayList<>(
                List.of(
                    new PreparedRenderType.Texture(
                        "Sampler0",
                        background.view,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                    new PreparedRenderType.Texture(
                        "Sampler1",
                        PortalSurfacePipelines.view(noise),
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)),
                    PortalSurfacePipelines.texture("Sampler2", color),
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
          pipeline = PortalSurfacePipelines.TEMPORAL;
          var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
          textures.add(new PreparedRenderType.Texture("PortalSceneDepth", scene.target().getDepthTextureView(), nearest));
          textures.add(new PreparedRenderType.Texture("PortalHistoryDepth", scene.previous().getDepthTextureView(), nearest));
        }
        var surface =
            PortalSurfacePipelines.surface(
                pipeline,
                reprojection == null
                    ? RenderSystem.getDynamicUniforms().writeTransform(view, tint, offset, texture)
                    : PortalTemporalTransforms.upload(view, tint, offset, texture, reprojection),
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
            PortalSurfacePipelines.texture("Sampler0", texture));
        // Sampler1 carries portal tint for additive particles and the refraction copy for refractive ones.
        if (batch.additive() && !batch.refract())
          bindings.add(PortalSurfacePipelines.texture("Sampler1", color));
        boolean postRefraction = batch.refract() && nativeOit;
        if (batch.refract() && !postRefraction) {
          if (background == null) background = prepareBackground();
          backgroundRegion =
              PortalScreenRegion.full(background.texture.getWidth(0), background.texture.getHeight(0));
          bindings.add(
              new PreparedRenderType.Texture(
                  "Sampler1",
                  background.view,
                  RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
        }
        var pipelines = batch.refract() ? PortalSurfacePipelines.REFRACTION
            : batch.additive() ? PortalSurfacePipelines.TINTED_PARTICLES : PortalSurfacePipelines.TRANSLUCENT_PARTICLES;
        var particleRenderType =
            PortalSurfacePipelines.particles(pipelines, postRefraction, transform, bindings);
        if (batch.persistentKey() != null) {
          // Keep the shared index format stable after the staged draws have captured it.
          RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS)
              .requestIndexCount(batch.vertices().size() / 4 * 6);
          if (oit) updateParticleGeometry(batch);
          draws.add(new PreparedDraw(particleRenderType, null, batch, null));
        } else {
          var geometry =
              staged.appendDraw(DefaultVertexFormat.POSITION_TEX_COLOR, PrimitiveTopology.QUADS);
          batch.write(staged.getVertexBuilder(geometry));
          draws.add(new PreparedDraw(particleRenderType, geometry, null, null));
        }
      }
    }
    groups.add(new PreparedGroup(draws, background, backgroundRegion, solid));
  }

  @Override
  public void finishPrepare(FeatureFrameContext context) {
    if (groups.isEmpty() || !Minecraft.getInstance().gameRenderer.useImprovedTransparency()) return;
    RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).resizeToRequestedIndexCount();
    if (groups.stream().anyMatch(group -> !group.solid && (group.backgroundRegion != null
        || group.draws.stream().anyMatch(draw -> PortalSurfacePipelines.isWave(draw.renderType))))) {
      PortalLevelDraws.beforeOit(() -> setupOit(context.stagedVertexBuffer()));
    }
  }

  private void setupOit(StagedVertexBuffer staged) {
    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var color = target.getColorTextureView();
    Background background = null;
    PortalScreenRegion region = null;
    List<OitPortalRefraction.Wave> waves = new ArrayList<>();
    for (var group : groups) {
      if (group.solid) continue;
      for (var draw : group.draws) {
        if (!PortalSurfacePipelines.isWave(draw.renderType)) continue;
        var geometry = draw.particles == null ? staged.getExecuteInfo(draw.geometry)
            : particleGeometry.get(draw.particles.persistentKey()).info();
        if (geometry != null) waves.add(new OitPortalRefraction.Wave(draw.renderType, geometry));
      }
      if (group.backgroundRegion != null) {
        background = group.background;
        region = group.backgroundRegion.union(region);
      }
    }
    if (region != null) copyBackground(background, color.texture(), region);
    if (!waves.isEmpty()) PortalLevelDraws.captureRefraction(target, waves);
  }

  private ParticleGeometry updateParticleGeometry(PortalParticleMesh.Batch batch) {
    var geometry = particleGeometry.computeIfAbsent(batch.persistentKey(), ignored -> new ParticleGeometry());
    geometry.update(batch, particleStorage);
    return geometry;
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
      FeatureFrameContext context, OitStage stage, RenderPass pass, int groupIndex,
      List<Submit> submits, boolean strictlyOrdered) {
    if (IrisShaders.shadowPass()) return;
    var group = groups.get(groupIndex);
    if (group.draws.isEmpty()) return;
    if (stage != null) {
      for (var draw : group.draws) {
        if (!PortalSurfacePipelines.supportsOit(draw.renderType, stage)) continue;
        var geometry = draw.particles == null
            ? context.stagedVertexBuffer().getExecuteInfo(draw.geometry)
            : particleGeometry.get(draw.particles.persistentKey()).info();
        if (geometry != null) draw.renderType.drawFromBufferOit(geometry, stage, pass);
      }
      return;
    }
    var draws = new ArrayList<SurfaceDraw>(group.draws.size());
    for (var draw : group.draws) {
      var geometry =
          draw.particles == null
              ? context.stagedVertexBuffer().getExecuteInfo(draw.geometry)
              : null;
      draws.add(new SurfaceDraw(draw.renderType, geometry, draw.particles, draw.query));
    }
    Runnable render = () -> executeSurfaces(group, draws);
    if (IrisShaders.active()) IrisEffectTarget.deferDraw(render);
    else if (group.solid) PortalLevelDraws.solid(render);
    else PortalLevelDraws.afterTerrain(render);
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
    var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
    var color = IrisEffectTarget.color(target);
    var depth = IrisEffectTarget.depth(target);
    if (group.backgroundRegion != null)
      copyBackground(group.background, color.texture(), group.backgroundRegion);
    // Upload persistent ribbons before opening the pass. Texture copies and buffer uploads
    // cannot be encoded inside it. All draws in this group use the same attachments.
    for (int i = 0; i < draws.size(); i++) {
      var draw = draws.get(i);
      if (draw.particles != null)
        draws.set(i, new SurfaceDraw(draw.renderType, updateParticleGeometry(draw.particles).info(), null, null));
    }
    try (var pass = PortalSurfacePipelines.begin("Portal surfaces", color, depth)) {
      for (var draw : draws) {
        if (draw.geometry == null) continue;
        try (var samples = draw.query == null ? null : draw.query.begin()) {
          PortalSurfacePipelines.draw(draw.renderType, draw.geometry, pass, color.texture().getFormat());
        }
      }
    }
  }

  private static void copyBackground(Background background, GpuTexture source, PortalScreenRegion region) {
    if (source.getWidth(0) != background.texture.getWidth(0)
        || source.getHeight(0) != background.texture.getHeight(0))
      region = PortalScreenRegion.full(source.getWidth(0), source.getHeight(0));
    PortalBackgroundCopy.copy(RenderSystem.getDevice().createCommandEncoder(),
        source, background.texture, region.x(), region.y(), region.width(), region.height());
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
