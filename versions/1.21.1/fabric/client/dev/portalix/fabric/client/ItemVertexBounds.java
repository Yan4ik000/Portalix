package dev.portalix.fabric.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** FRAPI models can emit an entire mesh without exposing a single BakedQuad. */
final class ItemVertexBounds implements VertexConsumer {
  private double radiusSquared;

  double radius() {
    return Math.sqrt(radiusSquared);
  }

  @Override
  public VertexConsumer addVertex(float x, float y, float z) {
    radiusSquared = Math.max(radiusSquared, x * x + y * y + z * z);
    return this;
  }

  @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
  @Override public VertexConsumer setUv(float u, float v) { return this; }
  @Override public VertexConsumer setUv1(int u, int v) { return this; }
  @Override public VertexConsumer setUv2(int u, int v) { return this; }
  @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
}
