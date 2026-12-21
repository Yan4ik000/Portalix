package dev.portalix.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.particle.PortalParticleMesh.Extent;
import dev.portalix.client.particle.PortalParticleMesh.Vertex;
import dev.portalix.client.particle.PortalParticleProgram.Renderer;
import dev.portalix.client.particle.PortalParticleSystem.Particle;
import dev.portalix.client.portal.render.PortalSurfaceMesh;
import java.util.AbstractList;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** A batch owns its arrays for as long as a deferred draw or a cached mesh can reference it. */
final class PortalParticleVertices extends AbstractList<Vertex> implements RandomAccess {
  // Sprites and trails store four xyz positions and one tint per quad.
  // Ribbons store a left/right pair, a tint and a scroll value per spline sample.
  private final float[] positions;
  private final int[] colors;
  private final float @Nullable [] scroll;
  private final int subdivisions;
  private final int quads;

  PortalParticleVertices(
      float[] positions, int[] colors, float @Nullable [] scroll, int subdivisions, int quads) {
    this.positions = positions;
    this.colors = colors;
    this.scroll = scroll;
    this.subdivisions = subdivisions;
    this.quads = quads;
  }

  static @Nullable PortalParticleVertices build(
      PortalParticleSystem.Collection collection, Vector3f right, Vector3f up, int stride,
      int textureWidth, int orientation) {
    var particles = collection.particles;
    if (collection.program.renderer instanceof Renderer.Rope rope) {
      if (orientation != 3)
        throw new IllegalStateException("Unsupported portal spline orientation " + orientation);
      if (particles.size() < 2 || rope.subdivisions() <= 0) return null;
      return PortalRibbonMesh.build(collection, rope, textureWidth);
    }

    int capacity = Math.ceilDiv(particles.size(), stride);
    float[] positions = new float[capacity * 12];
    int[] colors = new int[capacity];
    int count = 0;
    if (collection.program.renderer instanceof Renderer.Trail trail) {
      var normal = new Vector3f(right).cross(up);
      var velocity = new Vector3f();
      var side = new Vector3f();
      var start = new Vector3f();
      for (int index = 0; index < particles.size(); index += stride) {
        var p = particles.get(index);
        velocity.set(p.position).sub(p.previous).mul(60);
        float speed = velocity.length();
        if (speed == 0) continue;
        float length = Math.min(trail.maxLength(), speed)
            * Math.clamp((collection.time - p.born) / trail.fadeInTime(), 0, 1);
        side.set(velocity).cross(normal);
        if (side.lengthSquared() == 0) continue;
        side.normalize();
        start.set(p.position).sub(velocity.mul(length / speed));
        quad(positions, colors, count++, start, p.position, side, p);
      }
    } else {
      var x = new Vector3f();
      var y = new Vector3f();
      var offset = new Vector3f();
      var bottom = new Vector3f();
      var top = new Vector3f();
      for (int index = 0; index < particles.size(); index += stride) {
        var p = particles.get(index);
        float cos = (float) Math.cos(p.rotation), sin = (float) Math.sin(p.rotation);
        x.set(right).mul(cos).add(offset.set(up).mul(sin));
        y.set(up).mul(cos).sub(offset.set(right).mul(sin)).mul(p.radius);
        quad(positions, colors, count++, bottom.set(p.position).sub(y), top.set(p.position).add(y), x, p);
      }
    }
    return count == 0 ? null : new PortalParticleVertices(positions, colors, null, 0, count);
  }

  private static void quad(
      float[] positions, int[] colors, int index, Vector3f a, Vector3f b, Vector3f side, Particle particle) {
    var rgb = particle.rgb;
    colors[index] = color(ParticleColor.linearColor(rgb.x), ParticleColor.linearColor(rgb.y),
        ParticleColor.linearColor(rgb.z), ParticleColor.packedAlpha(particle.alpha * particle.alpha2));
    int offset = index * 12;
    point(positions, offset, a, side, -particle.radius);
    point(positions, offset + 3, a, side, particle.radius);
    point(positions, offset + 6, b, side, particle.radius);
    point(positions, offset + 9, b, side, -particle.radius);
  }

  static int color(float red, float green, float blue, float alpha) {
    return Math.clamp(Math.round(alpha * 255), 0, 255) << 24
        | Math.clamp(Math.round(red * 255), 0, 255) << 16
        | Math.clamp(Math.round(green * 255), 0, 255) << 8
        | Math.clamp(Math.round(blue * 255), 0, 255);
  }

  static void point(float[] out, int i, Vector3f center, Vector3f side, float offset) {
    out[i] = (center.x + side.x * offset) * PortalSurfaceMesh.GRID_STEP_X;
    out[i + 1] = (center.y + side.y * offset) * PortalSurfaceMesh.GRID_STEP_Y;
    out[i + 2] = (center.z + side.z * offset) * PortalSurfaceMesh.GRID_STEP_X;
  }

  Extent extent() {
    float x = 0, y = 0, z = 0;
    int end = scroll == null ? quads * 12 : positions.length;
    for (int i = 0; i < end; i += 3) {
      x = Math.max(x, Math.abs(positions[i]));
      y = Math.max(y, Math.abs(positions[i + 1]));
      z = Math.max(z, Math.abs(positions[i + 2]));
    }
    return new Extent(x, y, z);
  }

  @Override
  public int size() {
    return quads * 4;
  }

  // Keep the list view for callers inspecting the mesh. Uploads read the arrays directly.
  @Override
  public Vertex get(int index) {
    Objects.checkIndex(index, size());
    int quad = index / 4;
    int corner = index % 4;
    boolean right = corner == 1 || corner == 2;
    if (scroll == null)
      return vertex(index * 3, corner < 2 ? 0 : 1, right ? 1 : 0, colors[quad]);
    // Each completed segment contributes one more sample than it has quads.
    int sample = quad + quad / subdivisions + corner / 2;
    return vertex(sample * 6 + (right ? 3 : 0), right ? 0 : 1, scroll[sample], colors[sample]);
  }

  private Vertex vertex(int i, float u, float v, int color) {
    return new Vertex(positions[i], positions[i + 1], positions[i + 2], u, v, color);
  }

  static void write(List<Vertex> vertices, VertexConsumer builder) {
    if (vertices instanceof PortalParticleVertices packed) packed.write(builder);
    else for (var v : vertices) emit(builder, v.x(), v.y(), v.z(), v.u(), v.v(), v.color());
  }

  private void write(VertexConsumer builder) {
    if (scroll == null) {
      for (int q = 0; q < quads; q++) {
        int i = q * 12;
        write(builder, i, 0, 0, colors[q]);
        write(builder, i + 3, 0, 1, colors[q]);
        write(builder, i + 6, 1, 1, colors[q]);
        write(builder, i + 9, 1, 0, colors[q]);
      }
    } else {
      for (int base = 0; base < scroll.length; base += subdivisions + 1) {
        for (int s = base; s < base + subdivisions; s++) {
          int i = s * 6;
          write(builder, i, 1, scroll[s], colors[s]);
          write(builder, i + 3, 0, scroll[s], colors[s]);
          write(builder, i + 9, 0, scroll[s + 1], colors[s + 1]);
          write(builder, i + 6, 1, scroll[s + 1], colors[s + 1]);
        }
      }
    }
  }

  private void write(VertexConsumer builder, int i, float u, float v, int color) {
    emit(builder, positions[i], positions[i + 1], positions[i + 2], u, v, color);
  }

  private static void emit(VertexConsumer builder, float x, float y, float z, float u, float v, int color) {
    builder.addVertex(x, y, z).setColor(color).setUv(u, v).setOverlay(0).setLight(0).setNormal(0, 0, 1);
  }
}
