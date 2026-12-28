package dev.portalix.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.portal.render.PortalScreenRegion;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

record ParticleScreenBounds(float left, float bottom, float right, float top) {
  static final ParticleScreenBounds FULL_SCREEN = new ParticleScreenBounds(-1, -1, 1, 1);

  PortalScreenRegion area(int width, int height, PortalScreenRegion scissor) {
    int x = Math.max(0, (int) Math.floor((left + 1) * .5 * width) - 1);
    int y = Math.max(0, (int) Math.floor((bottom + 1) * .5 * height) - 1);
    int endX = Math.min(width, (int) Math.ceil((right + 1) * .5 * width) + 1);
    int endY = Math.min(height, (int) Math.ceil((top + 1) * .5 * height) + 1);
    if (scissor != null) {
      x = Math.max(x, scissor.x());
      y = Math.max(y, scissor.y());
      endX = Math.min(endX, scissor.x() + scissor.width());
      endY = Math.min(endY, scissor.y() + scissor.height());
    }
    return endX <= x || endY <= y ? null : new PortalScreenRegion(x, y, endX - x, endY - y);
  }

  abstract static class Tracker implements VertexConsumer {
    VertexConsumer delegate;
    private float minX = Float.POSITIVE_INFINITY, minY = minX, minZ = minX;
    private float maxX = Float.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;

    VertexConsumer wrap(VertexConsumer vertices) {
      delegate = vertices;
      return this;
    }

    ParticleScreenBounds project(Matrix4fc viewProjection) {
      if (minX == Float.POSITIVE_INFINITY) return null;
      float left = Float.POSITIVE_INFINITY, bottom = left;
      float right = Float.NEGATIVE_INFINITY, top = right;
      var clip = new Vector4f();
      for (int corner = 0; corner < 8; corner++) {
        viewProjection.transform(clip.set((corner & 1) == 0 ? minX : maxX,
            (corner & 2) == 0 ? minY : maxY, (corner & 4) == 0 ? minZ : maxZ, 1));
        if (clip.w <= 1e-5f) return ParticleScreenBounds.FULL_SCREEN;
        float x = clip.x / clip.w, y = clip.y / clip.w;
        left = Math.min(left, x);
        bottom = Math.min(bottom, y);
        right = Math.max(right, x);
        top = Math.max(top, y);
      }
      if (right < -1 || top < -1 || left > 1 || bottom > 1) return null;
      return new ParticleScreenBounds(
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
