package dev.portalix.client.render;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.ModResourceReload;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.portal.render.PortalScreenRegion;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.render.ParticleRenderTypes.Material;
import dev.portalix.client.render.PortalRenderQueue.CustomGeometryRenderer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class LinearParticleRenderer {
  private record Submit(PoseStack.Pose pose, Material material, CustomGeometryRenderer geometry) {}

  private static final PortalRenderQueue.Feature<Submit> SHOTS =
      new PortalRenderQueue.Feature<>(submits -> draw(submits, true));
  private static final PortalRenderQueue.Feature<Submit> ATTACHED =
      new PortalRenderQueue.Feature<>(submits -> draw(submits, false));
  private static final ByteBufferBuilder STORAGE = new ByteBufferBuilder(4096);
  private static final List<Group> DEFERRED = new ArrayList<>();
  private static VertexBuffer buffer;

  private LinearParticleRenderer() {}

  public static void submit(PortalRenderQueue collector, PoseStack pose, Material material,
      CustomGeometryRenderer geometry) {
    collector.add(Phase.AFTER_TERRAIN, SHOTS, new Submit(pose.last().copy(), material, geometry));
  }

  static void submitAttached(PortalRenderQueue collector, PoseStack pose, Material material,
      CustomGeometryRenderer geometry) {
    collector.add(Phase.TRANSLUCENT_CUSTOM_GEOMETRY, ATTACHED,
        new Submit(pose.last().copy(), material, geometry));
  }

  private static void draw(List<Submit> submits, boolean linear) {
    if (IrisShaders.shadowPass()) return;
    var tracker = linear && ModResourceReload.bundledParticleShaders() ? new BoundsTracker() : null;
    var modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
    var projection = linear ? PortalSceneManager.surfaceProjection() : new Matrix4f(RenderSystem.getProjectionMatrix());
    var batches = new LinkedHashMap<Material, List<Submit>>();
    for (var submit : submits)
      batches.computeIfAbsent(submit.material, unused -> new ArrayList<>()).add(submit);
    var meshes = new ArrayList<ParticleMesh>();
    try {
      for (var batch : batches.entrySet()) {
        var builder = new BufferBuilder(STORAGE, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        var vertices = tracker == null ? builder : tracker.wrap(builder);
        for (var submit : batch.getValue()) submit.geometry.render(submit.pose, vertices);
        var mesh = builder.build();
        if (mesh != null) meshes.add(new ParticleMesh(batch.getKey(), mesh));
      }
      if (meshes.isEmpty()) return;
      var bounds = tracker == null ? ParticleScreenBounds.FULL_SCREEN
          : tracker.project(new Matrix4f(projection).mul(modelView));
      var group = new Group(linear, bounds, projection, modelView, meshes);
      if (bounds == null) group.close();
      else if (IrisEffectTarget.supportsColorEffects()) group.execute();
      else {
        DEFERRED.add(group);
        IrisEffectTarget.deferDraw(() -> {
          DEFERRED.remove(group);
          group.execute();
        });
      }
    } catch (RuntimeException | Error failure) {
      meshes.forEach(ParticleMesh::close);
      throw failure;
    }
  }

  private static final class ParticleMesh implements AutoCloseable {
    final Material material;
    MeshData mesh;

    ParticleMesh(Material material, MeshData mesh) {
      this.material = material;
      this.mesh = mesh;
    }

    void upload() {
      if (buffer == null) buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
      buffer.bind();
      // VertexBuffer.upload takes ownership of MeshData, including on failure.
      var data = mesh;
      mesh = null;
      buffer.upload(data);
    }

    @Override
    public void close() {
      if (mesh != null) mesh.close();
      mesh = null;
    }
  }

  private record Group(boolean linear, ParticleScreenBounds bounds, Matrix4f projection,
      Matrix4f modelView, List<ParticleMesh> meshes) implements AutoCloseable {
    @SuppressWarnings("try")
    void execute() {
      try (var group = this; var ignored = IrisEffectTarget.begin();
          var pass = linear ? PortalDraw.world() : new PortalDraw()) {
        if (!linear) {
          emit(pass);
          return;
        }
        var target = PortalTextures.current(pass);
        var scissor = new int[4];
        glGetIntegerv(GL_SCISSOR_BOX, scissor);
        boolean enabled = glIsEnabled(GL_SCISSOR_TEST);
        var region = bounds.area(target.width(), target.height(), enabled
            ? new PortalScreenRegion(scissor[0], scissor[1], scissor[2], scissor[3]) : null);
        if (region == null) return;
        target.copy(pass, region);
        glEnable(GL_SCISSOR_TEST);
        glScissor(region.x(), region.y(), region.width(), region.height());
        try {
          target.light(pass, () -> emit(pass));
        } finally {
          glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
          if (!enabled) glDisable(GL_SCISSOR_TEST);
        }
      }
    }

    private void emit(PortalDraw pass) {
      glBlendFunc(GL_SRC_ALPHA, GL_ONE);
      var texture = new Matrix4f();
      var tint = new Vector4f(1);
      var offset = new Vector3f();
      for (var mesh : meshes) {
        var material = mesh.material;
        var shader = material.shader();
        shader.transforms(projection, modelView, texture, tint, offset);
        if (ModResourceReload.bundledParticleShaders())
          glUniform4i(shader.uniform("PortalixMaterial"), material.overbright(), material.spritecard() ? 1 : 0,
              material.tinted() ? 1 : 0, material.linear() ? 1 : 0);
        pass.texture(shader, "Sampler0", 0, PortalTextures.id(material.texture()));
        PortalDraw.enable(GL_DEPTH_TEST, !material.ignoreDepth());
        mesh.upload();
        buffer.draw();
      }
    }

    @Override
    public void close() {
      meshes.forEach(ParticleMesh::close);
      meshes.clear();
    }
  }

  public static void endFrame() {
    DEFERRED.forEach(Group::close);
    DEFERRED.clear();
  }

  public static void clearResources() {
    endFrame();
    if (buffer != null) buffer.close();
    buffer = null;
  }

  private static final class BoundsTracker extends ParticleScreenBounds.Tracker {}
}
