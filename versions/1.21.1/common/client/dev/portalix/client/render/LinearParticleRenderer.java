package dev.portalix.client.render;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import org.joml.Matrix4fc;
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
        if (tracker != null) tracker.delegate = builder;
        var vertices = tracker == null ? builder : tracker;
        for (var submit : batch.getValue()) submit.geometry.render(submit.pose, vertices);
        var mesh = builder.build();
        if (mesh != null) meshes.add(new ParticleMesh(batch.getKey(), mesh));
      }
      if (meshes.isEmpty()) return;
      var bounds = tracker == null ? ScreenBounds.FULL_SCREEN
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

  private record Group(boolean linear, ScreenBounds bounds, Matrix4f projection,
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
        var region = bounds.area(target.width(), target.height(), enabled ? scissor : null);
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

  private record ScreenBounds(float left, float bottom, float right, float top) {
    private static final ScreenBounds FULL_SCREEN = new ScreenBounds(-1, -1, 1, 1);

    PortalScreenRegion area(int width, int height, int[] scissor) {
      int x = Math.max(0, (int) Math.floor((left + 1) * .5 * width) - 1);
      int y = Math.max(0, (int) Math.floor((bottom + 1) * .5 * height) - 1);
      int endX = Math.min(width, (int) Math.ceil((right + 1) * .5 * width) + 1);
      int endY = Math.min(height, (int) Math.ceil((top + 1) * .5 * height) + 1);
      if (scissor != null) {
        x = Math.max(x, scissor[0]);
        y = Math.max(y, scissor[1]);
        endX = Math.min(endX, scissor[0] + scissor[2]);
        endY = Math.min(endY, scissor[1] + scissor[3]);
      }
      return endX <= x || endY <= y ? null : new PortalScreenRegion(x, y, endX - x, endY - y);
    }
  }

  private static final class BoundsTracker implements VertexConsumer {
    VertexConsumer delegate;
    private float minX = Float.POSITIVE_INFINITY, minY = minX, minZ = minX;
    private float maxX = Float.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;

    ScreenBounds project(Matrix4fc viewProjection) {
      if (minX == Float.POSITIVE_INFINITY) return null;
      float left = Float.POSITIVE_INFINITY, bottom = left;
      float right = Float.NEGATIVE_INFINITY, top = right;
      var clip = new Vector4f();
      for (int corner = 0; corner < 8; corner++) {
        viewProjection.transform(clip.set((corner & 1) == 0 ? minX : maxX,
            (corner & 2) == 0 ? minY : maxY, (corner & 4) == 0 ? minZ : maxZ, 1));
        if (clip.w <= 1e-5f) return ScreenBounds.FULL_SCREEN;
        float x = clip.x / clip.w, y = clip.y / clip.w;
        left = Math.min(left, x);
        bottom = Math.min(bottom, y);
        right = Math.max(right, x);
        top = Math.max(top, y);
      }
      if (right < -1 || top < -1 || left > 1 || bottom > 1) return null;
      return new ScreenBounds(
          Math.max(-1, left), Math.max(-1, bottom), Math.min(1, right), Math.min(1, top));
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
      minX = Math.min(minX, x);
      minY = Math.min(minY, y);
      minZ = Math.min(minZ, z);
      maxX = Math.max(maxX, x);
      maxY = Math.max(maxY, y);
      maxZ = Math.max(maxZ, z);
      delegate.addVertex(x, y, z);
      return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
      delegate.setColor(r, g, b, a);
      return this;
    }

    @Override
    public VertexConsumer setColor(int color) {
      delegate.setColor(color);
      return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
      delegate.setUv(u, v);
      return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
      delegate.setUv1(u, v);
      return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
      delegate.setUv2(u, v);
      return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
      delegate.setNormal(x, y, z);
      return this;
    }
  }
}
