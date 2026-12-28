package dev.portalix.client.portal.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.PortalixMod;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.particle.PortalParticleMesh;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.scene.PortalOcclusionHistory;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.PortalDraw;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.client.render.PortalShader.Program;
import dev.portalix.client.render.PortalTextures;
import dev.portalix.item.PortalGunVariant;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

public final class PortalSurfaceRenderer {
  private static final PortalSurfaceRenderer INSTANCE = new PortalSurfaceRenderer();
  private static final PortalRenderQueue.Feature<Submit> FEATURE = new PortalRenderQueue.Feature<>(INSTANCE::draw);
  // Iris HandRenderer scales clip-space Z by 1/8 before the perspective divide.
  private static final float HAND_CLIP_Z = .125F;

  private final Map<Object, ParticleGeometry> particleGeometry = new IdentityHashMap<>();
  private final ByteBufferBuilder storage = new ByteBufferBuilder(4096);

  private PortalSurfaceRenderer() {}

  public static void warmupPipelines() {
    PortalDraw.warmup();
  }

  public static void clearResources() {
    LinearParticleRenderer.clearResources();
    PortalTextures.clear();
    PortalDraw.clear();
    INSTANCE.particleGeometry.values().forEach(geometry -> geometry.vertices.close());
    INSTANCE.particleGeometry.clear();
  }

  public static void endFrame() {
    LinearParticleRenderer.endFrame();
    PortalTextures.endFrame();
    INSTANCE.particleGeometry.values().removeIf(geometry -> {
      if (geometry.used) {
        geometry.used = false;
        return false;
      }
      geometry.vertices.close();
      return true;
    });
  }

  private final class ParticleGeometry {
    final VertexBuffer vertices = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    PortalParticleMesh.Batch uploaded;
    boolean used;

    void draw(PortalParticleMesh.Batch batch) {
      used = true;
      vertices.bind();
      if (uploaded != batch) {
        var builder = new BufferBuilder(storage, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        batch.write(builder);
        vertices.upload(builder.buildOrThrow());
        uploaded = batch;
      }
      vertices.draw();
    }
  }

  private record PreparedDraw(
      PortalOcclusionHistory.Query query,
      List<PortalSurfaceMesh.Vertex> surface, PortalParticleMesh.Batch particles,
      Matrix4f texture, Vector4f tint, Vector3f offset, int sampler1, int color,
      PortalSceneManager.Scene scene, boolean writeDepth) {}

  private static boolean reachesDepth(List<PortalSurfaceMesh.Vertex> mesh, Matrix4f viewProjection, float depth) {
    // The surface shader survives near clipping, but the supporting wall normally
    // supplies its depth. Without that depth local clouds draw over the remote sky.
    var clip = new Vector4f();
    for (var vertex : mesh) {
      var p = vertex.point();
      viewProjection.transform(clip.set((float) p.x, (float) p.y, (float) p.z, 1));
      if (clip.z <= depth * clip.w) return true;
    }
    return false;
  }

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
      queue.add(surface && IrisShaders.active() ? Phase.BEFORE_ENTITIES : phase, FEATURE, this);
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
    var surfaces = new PortalSurfaceMesh();
    var projection = PortalSceneManager.surfaceProjection();
    var modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
    var viewProjection = new Matrix4f(projection).mul(modelView);
    List<PreparedDraw> draws = new ArrayList<>(submits.size());
    for (var submit : submits) {
      var endpoint = submit.endpoint;
      var basis = surfaces.basis(endpoint);
      List<PortalSurfaceMesh.Vertex> mesh = List.of();
      if (submit.surface && submit.open > 0) {
        mesh = surfaces.mesh(endpoint, submit.camera, viewProjection);
      }
      int color = PortalTextures.id(PortalixMod.id("textures/portals/models/portals/portal-"
          + (submit.orange ? "orange" : "blue") + "-color.png"));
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
        int noise = PortalTextures.id(PortalixMod.id(
            "textures/portals/models/portals/noise-blur-256x256.png"));
        int rgb = tintedRim ? submit.variant.rimColor(submit.orange) : 0;
        var draw = new PreparedDraw(PortalOcclusionHistory.query(endpoint), mesh, null,
            PortalSurfaceMesh.surfaceTextureTransform(
                basis, scene == null ? null : scene.uvTransform(), scene == null ? 0 : scene.phase(), tintedRim, false),
            PortalSurfaceMesh.surfaceColor(endpoint, submit.camera, rgb),
            new Vector3f(submit.open, staticAmount, submit.time), noise, color,
            scene,
            scene != null && !IrisShaders.active() && reachesDepth(mesh, viewProjection, -1));
        if (scene != null && IrisShaders.active() && !PortalSceneManager.isPortalView()
            && client.options.getCameraType().isFirstPerson() && reachesDepth(mesh, viewProjection, HAND_CLIP_Z))
          reserveHandDepth(draw, projection, modelView);
        draws.add(draw);
      }
      if (submit.particles.isEmpty()) continue;
      Vec3 plane = endpoint.center().subtract(submit.camera);
      Vec3 center = plane.add(endpoint.normal().scale(PortalSurfaceMesh.NORMAL_OFFSET));
      var batches = submit.particles;
      if (ModResourceReload.bundledPortalParticleTransform())
        batches = surfaces.visibleParticles(batches, viewProjection, basis, center, submit.open);
      var texture = PortalSurfaceMesh.particleTextureTransform(basis, plane, submit.open, submit.active, tintedRim, false);
      for (var batch : batches) {
        if (batch.refract()) backgroundRegion = PortalScreenRegion.full(width, height);
        draws.add(new PreparedDraw(null, null, batch, texture, new Vector4f(1), center.toVector3f(),
            color, PortalTextures.id(batch.texture().id()), null, false));
      }
    }
    if (draws.isEmpty()) return;
    var region = backgroundRegion;
    Runnable pass = () -> execute(draws, region, width, height, projection, modelView);
    if (IrisShaders.active()) IrisEffectTarget.deferDraw(pass);
    else pass.run();
  }

  @SuppressWarnings("try")
  private static void reserveHandDepth(PreparedDraw draw, Matrix4f projection, Matrix4f modelView) {
    // At arm's length the supporting wall can reject hand fragments before Iris
    // saves their depth. Move only that part of the opening behind the hand, while
    // the depth buffer still contains terrain alone. Entities keep their own depth.
    try (var ignored = IrisEffectTarget.begin(); var pass = PortalDraw.world()) {
      var shader = Program.HAND_DEPTH.shader();
      shader.transforms(projection, modelView, draw.texture, draw.tint, draw.offset);
      GL20.glUniform1f(shader.uniform("HandClipZ"), HAND_CLIP_Z);
      GL20.glUniform1f(shader.uniform("Radius"), PortalOpeningAnimation.apertureScale(draw.offset.x));
      GL11.glColorMask(false, false, false, false);
      GL11.glDepthMask(true);
      GL11.glDepthFunc(GL11.GL_GREATER);
      PortalDraw.draw(VertexFormat.Mode.TRIANGLES, builder -> PortalSurfaceMesh.write(draw.surface, builder));
    }
  }

  @SuppressWarnings("try")
  private void execute(List<PreparedDraw> draws, PortalScreenRegion region, int width, int height,
      Matrix4f projection, Matrix4f modelView) {
    try (var ignored = IrisEffectTarget.begin(); var pass = PortalDraw.world()) {
      // Ordinary particles do not sample the scene. The surface still uses the
      // background dimensions for its UV transform even when it needs no copy.
      var background = region == null ? null : PortalTextures.current(pass);
      if (region != null) {
        if (background.width() != width || background.height() != height)
          region = PortalScreenRegion.full(background.width(), background.height());
        background.copy(pass, region);
      }
      var depth = IrisShaders.active() ? IrisShaders.portalDepthTextures() : null;
      for (var draw : draws) {
        var batch = draw.particles;
        if (batch == null) {
          if (background == null) background = PortalTextures.current(pass);
          var shader = (depth != null ? Program.IRIS_HAND
              : IrisShaders.active() ? Program.IRIS_VIEW : Program.SURFACE).shader();
          shader.transforms(projection, modelView, draw.texture, draw.tint, draw.offset);
          pass.linear(shader, "Sampler0", 0, background.background(), false);
          pass.linear(shader, "Sampler1", 1, draw.sampler1, true);
          pass.texture(shader, "Sampler2", 2, draw.color);
          var scene = draw.scene;
          pass.linear(shader, "PortalScene", 3,
              scene == null || scene.target() == null ? background.background() : scene.target().getColorTextureId(), false);
          if (scene != null && scene.previous() != null) {
            pass.linear(shader, "PortalHistory", 4, scene.previous().getColorTextureId(), false);
            if (scene.reprojection() != null) {
              shader.matrix("PortalReprojection", scene.reprojection());
              pass.texture(shader, "PortalSceneDepth", 5, scene.target().getDepthTextureId());
              pass.texture(shader, "PortalHistoryDepth", 6, scene.previous().getDepthTextureId());
            }
          }
          if (depth != null) {
            pass.texture(shader, "PortalWorldDepth", 4, depth.world());
            pass.texture(shader, "PortalHandDepth", 5, depth.hand());
          }
          if (draw.writeDepth) GL11.glDepthMask(true);
          try (var samples = draw.query == null ? null : draw.query.begin()) {
            PortalDraw.draw(VertexFormat.Mode.TRIANGLES, builder -> PortalSurfaceMesh.write(draw.surface, builder));
          }
          if (draw.writeDepth) GL11.glDepthMask(false);
        } else {
          var shader = (batch.refract() ? Program.REFRACTION
              : batch.additive() ? Program.TINTED_RIM : Program.RIM).shader();
          shader.transforms(projection, modelView, draw.texture, draw.tint, draw.offset);
          pass.texture(shader, "Sampler0", 0, draw.color);
          if (batch.refract()) pass.linear(shader, "Sampler1", 1, background.background(), false);
          else if (batch.additive()) pass.texture(shader, "Sampler1", 1, draw.sampler1);
          if (batch.persistentKey() == null) PortalDraw.draw(VertexFormat.Mode.QUADS, batch::write);
          else particleGeometry.computeIfAbsent(batch.persistentKey(), unused -> new ParticleGeometry()).draw(batch);
        }
      }
    }
  }
}
