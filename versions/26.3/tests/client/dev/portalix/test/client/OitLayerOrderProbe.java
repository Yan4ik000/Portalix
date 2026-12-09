package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPass;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Renders overlapping translucent quads through the vanilla OIT stages and Portalix capture. */
public final class OitLayerOrderProbe {
  private static final int WIDTH = 64;
  private static final int HEIGHT = 32;
  private static final int BACKDROP_RIGHT = 0xffaaaaaa;
  private static final int[] LEFT = {0x90ff0000, 0x900000ff, 0x90cac000};
  private static final int[] RIGHT = {0x9000ff00, 0x90ffffff, 0x9000ffff};

  private OitLayerOrderProbe() {}

  public static CompletableFuture<Void> verify(
      RenderPipeline waveDepth, RenderPipeline wave, int transmittanceTargets) {
    var previousProjection = RenderSystem.getProjectionMatrixBuffer();
    var previousType = RenderSystem.getProjectionType();
    var device = RenderSystem.getDevice();
    var zeroToOne = device.getDeviceInfo().isZZeroToOne();
    var perspective = new Matrix4f().zero().m00(1).m11(1)
        .m22(zeroToOne ? 0 : 1).m23(-1).m32(zeroToOne ? 1 : 2);
    try (var projection = new ProjectionMatrixBuffer("OIT layer probe")) {
      RenderSystem.setProjectionMatrix(projection.getBuffer(perspective), ProjectionType.PERSPECTIVE);
      var identity = new Matrix4f();
      var transforms = RenderSystem.getDynamicUniforms().writeTransform(
          identity, new Vector4f(1), new Vector3f(), identity);
      return CompletableFuture.allOf(
          verifyLayout(waveDepth, wave, transforms, transmittanceTargets, 3, 2, 4, 20),
          verifyLayout(waveDepth, wave, transforms, transmittanceTargets, 3.5f, 4, 4.1f, 20),
          verifyLayout(waveDepth, wave, transforms, transmittanceTargets, 3, 1.5f, 2, 2.5f));
    } finally {
      RenderSystem.setProjectionMatrix(previousProjection, previousType);
    }
  }

  private static CompletableFuture<Void> verifyLayout(RenderPipeline waveDepth, RenderPipeline wave,
      GpuBufferSlice transforms, int transmittanceTargets, float waveDistance, float... distances) {
    var textures = new ArrayList<TextureTarget>();
    try (var layers = new OitRefractionLayers(GraphicsResourceAllocator.UNPOOLED, WIDTH, HEIGHT);
        var backdrop = new NativeImage(WIDTH, HEIGHT, false);
        var waveVertices = waveGeometry(waveDistance);
        var originalVertices = sceneGeometry(waveDistance, distances, false);
        var expectedVertices = sceneGeometry(waveDistance, distances, true)) {
      var encoder = RenderSystem.getDevice().createCommandEncoder();
      var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      var opaque = target(textures, "Probe opaque", GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
      var scene = target(textures, "Probe scene", GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
      var output = target(textures, "Probe output", GpuFormat.RGBA8_UNORM, null);
      var expected = target(textures, "Probe reference", GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
      var normal = target(textures, "Probe normal", GpuFormat.RGBA8_UNORM, null);
      var bounds = target(textures, "Probe depth bounds", GpuFormat.RGBA32_FLOAT, null);
      var accumulated = target(textures, "Probe accumulation", GpuFormat.RGBA16_FLOAT, null);
      var coeffs = new GpuTextureView[transmittanceTargets];
      for (int i = 0; i < coeffs.length; i++)
        coeffs[i] = target(textures, "Probe coefficients", GpuFormat.RGBA16_FLOAT, null).getColorTextureView();

      encoder.clearDepthTexture(opaque.getDepthTexture(), 0);
      for (int y = 0; y < HEIGHT; y++) {
        for (int x = 0; x < WIDTH; x++)
          backdrop.setPixel(x, y, x < WIDTH / 2 ? 0xff141414 : BACKDROP_RIGHT);
      }
      encoder.writeToTexture(opaque.getColorTexture(), backdrop);
      // A flat normal with this X component offsets the wave sample 16 pixels right.
      encoder.clearColorTexture(normal.getColorTexture(), new Vector4f(191f / 255, 128f / 255, 0, 1));

      try (var pass = encoder.createRenderPass(RenderPassDescriptor.builder(() -> "Probe wave depth")
          .withDepthAttachment(layers.waveDepth()).build())) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(waveDepth));
        pass.setUniform("Sampler0", normal.getColorTextureView(), nearest);
        pass.setUniform("OpaqueDepth", opaque.getDepthTextureView(), nearest);
        draw(pass, transforms, waveVertices, 1);
      }

      renderScene(encoder, expected, opaque, bounds, coeffs, accumulated, transforms, expectedVertices, null);
      renderScene(encoder, scene, opaque, bounds, coeffs, accumulated, transforms, originalVertices, layers);
      check(layers.complete(), "The translucent material did not use the Portalix OIT capture pipeline");

      output.copyColorFrom(scene);
      try (var pass = encoder.createRenderPass(() -> "Probe closing refraction",
          output.getColorTextureView(), Optional.empty())) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(wave));
        pass.setUniform("Sampler0", normal.getColorTextureView(), nearest);
        pass.setUniform("OpaqueColor", opaque.getColorTextureView(), nearest);
        pass.setUniform("OpaqueDepth", opaque.getDepthTextureView(), nearest);
        pass.setUniform("CompositedColor", scene.getColorTextureView(), nearest);
        pass.setUniform("PortalWaveDepth", layers.waveDepth(), nearest);
        pass.setUniform("PortalForeground", layers.foreground(), nearest);
        pass.setUniform("PortalAccumulated", accumulated.getColorTextureView(), nearest);
        bindOit(pass, bounds, coeffs);
        draw(pass, transforms, waveVertices, 1);
      }

      return FrameCapture.readPixels(output).thenCombine(FrameCapture.readPixels(expected), (actual, reference) -> {
        for (int x = 22; x < 27; x++) {
          int offset = HEIGHT / 2 * WIDTH + x;
          assertColor(actual[offset], reference[offset], waveDistance, distances);
        }
        return null;
      });
    } finally {
      textures.forEach(TextureTarget::destroyBuffers);
    }
  }

  private static void renderScene(CommandEncoder encoder, TextureTarget output, TextureTarget opaque,
      TextureTarget bounds, GpuTextureView[] coeffs, TextureTarget accumulated, GpuBufferSlice transforms,
      GpuBuffer vertices, OitRefractionLayers layers) {
    if (layers == null) {
      float gray = (BACKDROP_RIGHT & 255) / 255f;
      encoder.clearColorTexture(output.getColorTexture(), new Vector4f(gray, gray, gray, 1));
    } else {
      output.copyColorFrom(opaque);
    }
    var depth = opaque.getDepthTextureView();
    encoder.clearColorTexture(bounds.getColorTexture(), new Vector4f(-Float.MAX_VALUE, 0, 0, 0));
    encoder.clearColorTexture(accumulated.getColorTexture(), new Vector4f());
    for (var coeff : coeffs) encoder.clearColorTexture(coeff.texture(), new Vector4f());

    var material = RenderPipelines.OIT_DEBUG_QUADS;
    var params = new OitRenderPassProvider.Parameters(bounds.getColorTextureView(), coeffs,
        accumulated.getColorTextureView(), depth);

    for (var stage : List.of(OitStage.DEPTH_BOUNDS, OitStage.TRANSMITTANCE)) {
      try (var pass = OitRenderPassProvider.createRenderPass(stage, () -> "Probe glass", params)) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(material.getPipeline(stage)));
        draw(pass, transforms, vertices, 6);
      }
    }

    var accumulate = RenderPassDescriptor.builder(() -> "Probe glass accumulation")
        .withColorAttachment(accumulated.getColorTextureView()).withDepthAttachment(depth).build();
    try (var pass = encoder.createRenderPass(layers == null ? accumulate : layers.accumulate(accumulate))) {
      if (layers != null) {
        ((OitRefractionPass) pass).portalix$capture(layers);
        pass.setUniform("PortalWaveDepth", layers.waveDepth(),
            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      }
      pass.setPipeline(RenderSystem.getCompiledPipeline(material.accumulatePipeline()));
      bindOit(pass, bounds, coeffs);
      draw(pass, transforms, vertices, 6);
    }

    try (var pass = encoder.createRenderPass(() -> "Probe glass composite",
        output.getColorTextureView(), Optional.empty(), output.getDepthTextureView(), OptionalDouble.of(0))) {
      pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_COMPOSITE));
      RenderSystem.bindDefaultUniforms(pass);
      pass.setUniform("Sampler0", accumulated.getColorTextureView(),
          RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      bindOit(pass, bounds, coeffs);
      pass.draw(3, 1, 0, 0);
    }
  }

  private static void bindOit(RenderPass pass, TextureTarget bounds, GpuTextureView[] coeffs) {
    var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    pass.setUniform("DepthBoundsSampler", bounds.getColorTextureView(), nearest);
    for (int i = 0; i < coeffs.length; i++) pass.setUniform("Coeff" + i, coeffs[i], nearest);
  }

  private static void draw(RenderPass pass, GpuBufferSlice transforms, GpuBuffer vertices, int quads) {
    RenderSystem.bindDefaultUniforms(pass);
    pass.setUniform("DynamicTransforms", transforms);
    var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
    pass.setVertexBuffer(0, vertices.slice());
    pass.setIndexBuffer(indices.getBuffer(quads * 6), indices.type());
    pass.drawIndexed(quads * 6, 1, 0, 0, 0);
  }

  private static TextureTarget target(List<TextureTarget> owned, String name, GpuFormat color, GpuFormat depth) {
    var target = new TextureTarget(name, WIDTH, HEIGHT, color, depth);
    owned.add(target);
    return target;
  }

  private static GpuBuffer waveGeometry(float distance) {
    try (var storage = new ByteBufferBuilder(256)) {
      var builder = new BufferBuilder(storage, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
      builder.addVertex(-distance, -distance, -distance).setUv(.5f, .5f).setColor(-1);
      builder.addVertex(distance, -distance, -distance).setUv(.5f, .5f).setColor(-1);
      builder.addVertex(distance, distance, -distance).setUv(.5f, .5f).setColor(-1);
      builder.addVertex(-distance, distance, -distance).setUv(.5f, .5f).setColor(-1);
      return upload(builder);
    }
  }

  private static GpuBuffer sceneGeometry(float waveDistance, float[] distances, boolean reference) {
    try (var storage = new ByteBufferBuilder(512)) {
      var builder = new BufferBuilder(storage, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
      for (int i = 0; i < distances.length; i++) {
        float distance = distances[i];
        // The reference left half keeps the source foreground and uses the displaced rear colors.
        quad(builder, -distance, 0, distance, reference && distance > waveDistance ? RIGHT[i] : LEFT[i]);
        quad(builder, 0, distance, distance, RIGHT[i]);
      }
      return upload(builder);
    }
  }

  private static void quad(BufferBuilder builder, float left, float right, float distance, int color) {
    builder.addVertex(left, -distance, -distance).setColor(color);
    builder.addVertex(right, -distance, -distance).setColor(color);
    builder.addVertex(right, distance, -distance).setColor(color);
    builder.addVertex(left, distance, -distance).setColor(color);
  }

  private static GpuBuffer upload(BufferBuilder builder) {
    try (var mesh = builder.buildOrThrow()) {
      return RenderSystem.getDevice().createBuffer(
          () -> "OIT refraction probe vertices", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
    }
  }

  private static void assertColor(int actual, int expected, float wave, float[] layers) {
    for (int shift : new int[] {0, 8, 16}) {
      int delta = Math.abs((actual >> shift & 255) - (expected >> shift & 255));
      check(delta <= 3, "OIT wave at " + wave + " and translucent layers " + Arrays.toString(layers)
          + " produced 0x" + Integer.toHexString(actual) + ", expected 0x" + Integer.toHexString(expected));
    }
  }
}
