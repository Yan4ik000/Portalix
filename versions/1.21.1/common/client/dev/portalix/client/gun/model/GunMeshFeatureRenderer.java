package dev.portalix.client.gun.model;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.compat.iris.IrisEffectTarget;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.client.gun.model.GunMaterialTypes.Kind;
import dev.portalix.client.mixin.gun.GunLightAccessor;
import dev.portalix.client.mixin.gun.GunLightTextureAccessor;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.render.PortalDraw;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.client.render.PortalShader;
import dev.portalix.client.render.PortalTextures;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

final class GunMeshFeatureRenderer {
  private static final PortalRenderQueue.Feature<Submit> FEATURE =
      new PortalRenderQueue.Feature<>(GunMeshFeatureRenderer::draw, submit -> submit.lease.close());

  private GunMeshFeatureRenderer() {}

  record Submit(Matrix4f pose, GunMaterialTypes pass, Geometry geometry, Supplier<Vertices> vertices,
      int light, GunModel.PoseLease lease, IrisDrawContext shaders, SurfaceLight surfaceLight)
      implements PortalRenderQueue.Submission {
    @Override
    public void enqueue(PortalRenderQueue queue, Phase phase) {
      queue.add(phase, FEATURE, this);
    }
  }

  record SurfaceLight(Vector3f origin, int color) {}

  private static void draw(List<Submit> submits) {
    if (submits.getFirst().shaders != null) {
      for (var submit : submits) drawIris(submit);
      return;
    }
    try (var draw = new PortalDraw()) {
      for (var submit : submits) draw(draw, submit);
    }
  }

  private static void draw(PortalDraw draw, Submit submit) {
    var pass = submit.pass;
    var shader = pass.shader();
    shader.transforms(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(),
        submit.pose, new Vector4f(1), new Vector3f(submit.light & 65535, submit.light >>> 16, 0));
    int texture = PortalTextures.id(pass.texture());
    draw.texture(shader, "Sampler0", 0, texture);
    if (!pass.blending() && pass.kind() != Kind.ICON) {
      var directions = GunLightAccessor.portalix$directions();
      shader.vector("Light0_Direction", directions[0]);
      shader.vector("Light1_Direction", directions[1]);
      var lightMap = (GunLightTextureAccessor) Minecraft.getInstance().gameRenderer.lightTexture();
      draw.texture(shader, "Sampler2", 2, lightMap.portalix$lightTexture().getId());
    }
    glUniform1f(shader.uniform("FogStart"), RenderSystem.getShaderFogStart());
    glUniform1f(shader.uniform("FogEnd"), RenderSystem.getShaderFogEnd());
    glUniform1i(shader.uniform("FogShape"), RenderSystem.getShaderFogShape().getIndex());
    glUniform4fv(shader.uniform("FogColor"), RenderSystem.getShaderFogColor());
    PortalDraw.enable(GL_CULL_FACE, pass.kind() == Kind.HAND);
    PortalDraw.enable(GL_BLEND, pass.blending());
    if (pass.blending()) glBlendFunc(GL_SRC_ALPHA, GL_ONE);
    glDepthMask(!pass.blending());
    glColorMask(true, true, true, true);
    var vertices = submit.vertices.get();
    submit.geometry.bind(vertices, GunVertexAbi.FORMAT, 0).draw();
    if (submit.surfaceLight != null) indicator(draw, submit, texture, vertices);
  }

  @SuppressWarnings("try")
  private static void drawIris(Submit submit) {
    var type = submit.pass.irisType();
    var modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(submit.pose);
    try (var ignored = submit.shaders.begin()) {
      var vertices = submit.vertices.get();
      type.setupRenderState();
      boolean additive = submit.pass.kind() == Kind.ADDITIVE;
      try {
        if (additive) {
          // Iris supplies the entity program. Translucent gun materials use lightning blending.
          RenderSystem.blendFunc(GL_SRC_ALPHA, GL_ONE);
          RenderSystem.disableCull();
        }
        var buffer = submit.geometry.bind(vertices, type.format(), submit.light);
        buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
      } finally {
        VertexBuffer.unbind();
        if (additive) RenderSystem.enableCull();
        type.clearRenderState();
      }
      if (submit.surfaceLight != null && !IrisShaders.shadowPass() && IrisEffectTarget.supportsColorEffects()) {
        try (var target = IrisEffectTarget.begin(); var draw = new PortalDraw()) {
          indicator(draw, submit, PortalTextures.id(submit.pass.texture()), vertices);
        }
      }
    }
  }

  private static void indicator(PortalDraw draw, Submit submit, int texture, Vertices vertices) {
    var light = submit.surfaceLight;
    int rgb = light.color;
    var tint = new Vector4f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1);
    var shader = PortalShader.Program.INDICATOR.shader();
    shader.transforms(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(),
        submit.pose, tint, light.origin);
    draw.texture(shader, "Sampler0", 0, texture);
    glEnable(GL_BLEND);
    glDisable(GL_CULL_FACE);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE);
    glDepthMask(false);
    glColorMask(true, true, true, false);
    submit.geometry.bind(vertices, GunVertexAbi.FORMAT, 0).draw();
  }

  static final class Vertices {
    final float[] values;
    long revision;

    Vertices(float[] values) {
      this.values = values;
    }
  }

  static final class Geometry implements AutoCloseable {
    private final boolean mirrored;
    private final Map<VertexFormat, Uploaded> uploads = new IdentityHashMap<>();

    Geometry(boolean mirrored) {
      this.mirrored = mirrored;
    }

    void upload(Vertices vertices) {
      bind(vertices, GunVertexAbi.FORMAT, 0);
      VertexBuffer.unbind();
    }

    private VertexBuffer bind(Vertices dataVertices, VertexFormat format, int light) {
      Uploaded geometry = uploads.computeIfAbsent(format, ignored -> new Uploaded());
      float[] vertices = dataVertices.values;
      long shaderContext = IrisDrawContext.vertexKey();
      geometry.buffer.bind();
      if (geometry.previous != dataVertices
          || geometry.revision != dataVertices.revision) {
        try (ByteBufferBuilder storage =
            new ByteBufferBuilder(vertices.length / 24 * 4 * format.getVertexSize())) {
          BufferBuilder builder = new BufferBuilder(storage, VertexFormat.Mode.QUADS, format);
          for (int tri = 0; tri < vertices.length; tri += 24) {
            for (int corner = 0; corner < 4; corner++) {
              int vertex = mirrored ? (corner == 0 ? 0 : corner == 1 ? 2 : 1) : Math.min(corner, 2);
              int offset = tri + vertex * 8;
              builder
                  .addVertex(vertices[offset], vertices[offset + 1], vertices[offset + 2])
                  .setColor(-1)
                  .setUv(vertices[offset + 6], vertices[offset + 7])
                  .setOverlay(OverlayTexture.NO_OVERLAY)
                  .setLight(light)
                  .setNormal(vertices[offset + 3], vertices[offset + 4], vertices[offset + 5]);
            }
          }
          MeshData data = builder.buildOrThrow();
          try {
            var vertexBuffer = data.vertexBuffer();
            geometry.format = data.drawState().format();
            if (GunVertexAbi.mutableAttributes(geometry.format)) {
              if (geometry.encoded == null
                  || geometry.encoded.capacity() < vertexBuffer.remaining()) {
                var replacement =
                    MemoryUtil.memAlloc(vertexBuffer.remaining()).order(ByteOrder.nativeOrder());
                if (geometry.encoded != null) MemoryUtil.memFree(geometry.encoded);
                geometry.encoded = replacement;
              }
              geometry.encoded.clear().limit(vertexBuffer.remaining());
              geometry.encoded.put(
                  0, vertexBuffer, vertexBuffer.position(), vertexBuffer.remaining());
            }
          } catch (RuntimeException | Error failure) {
            data.close();
            throw failure;
          }
          geometry.buffer.upload(data);
        }
        geometry.previous = dataVertices;
        geometry.revision = dataVertices.revision;
        geometry.light = light;
        geometry.shaderContext = shaderContext;
      } else if (geometry.light != light || geometry.shaderContext != shaderContext) {
        if (GunVertexAbi.update(geometry.encoded, geometry.format, geometry.light, light,
            geometry.shaderContext, shaderContext)) {
          // Keep the vertex array and Iris' generated attributes when only packed lighting changes.
          glBindBuffer(GL_ARRAY_BUFFER, glGetVertexAttribi(0, GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING));
          glBufferSubData(GL_ARRAY_BUFFER, 0, geometry.encoded);
        }
        geometry.light = light;
        geometry.shaderContext = shaderContext;
      }
      return geometry.buffer;
    }

    @Override
    public void close() {
      for (Uploaded geometry : uploads.values()) {
        geometry.buffer.close();
        if (geometry.encoded != null) MemoryUtil.memFree(geometry.encoded);
      }
      uploads.clear();
    }

    private static final class Uploaded {
      final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
      ByteBuffer encoded;
      VertexFormat format;
      Vertices previous;
      long revision;
      int light;
      long shaderContext;
    }
  }
}
