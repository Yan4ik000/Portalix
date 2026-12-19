package dev.portalix.client.render;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

public final class ParticleGeometry {
  private static final int FULL_BRIGHT_LIGHT = 15728880;

  public static void strip(
      Pose pose,
      VertexConsumer consumer,
      Vector3f start,
      Vector3f end,
      Vector3f sideA,
      Vector3f sideB,
      float radiusA,
      float radiusB,
      float v0,
      float v1,
      int r,
      int g,
      int b,
      int alphaA,
      int alphaB) {
    strip(
        pose, consumer, start, end, sideA, sideB, radiusA, radiusB, v0, v1, r, g, b, r, g, b,
        alphaA, alphaB);
  }

  public static void strip(
      Pose pose,
      VertexConsumer consumer,
      Vector3f start,
      Vector3f end,
      Vector3f sideA,
      Vector3f sideB,
      float radiusA,
      float radiusB,
      float v0,
      float v1,
      int rA,
      int gA,
      int bA,
      int rB,
      int gB,
      int bB,
      int alphaA,
      int alphaB) {
    for (int corner = 0; corner < 4; corner++) {
      boolean first = corner < 2;
      Vector3f point = first ? start : end;
      Vector3f side = first ? sideA : sideB;
      float scale = (corner != 0 && corner != 3 ? 1 : -1) * (first ? radiusA : radiusB);
      consumer.addVertex(
              pose.pose(),
              point.x + side.x * scale,
              point.y + side.y * scale,
              point.z + side.z * scale)
          .setColor(
              first ? rA : rB, first ? gA : gB, first ? bA : bB, first ? alphaA : alphaB)
          .setUv(corner != 0 && corner != 3 ? 1.0F : 0.0F, first ? v0 : v1)
          .setOverlay(0)
          .setLight(FULL_BRIGHT_LIGHT)
          .setNormal(0.0F, 1.0F, 0.0F);
    }
  }

  public static void sprite(
      Pose pose,
      VertexConsumer consumer,
      Vector3f center,
      Vector3f right,
      Vector3f up,
      float radius,
      int r,
      int g,
      int b,
      int alpha) {
    sprite(pose, consumer, center, right, up, radius, r, g, b, alpha, 1.0F);
  }

  public static void sprite(
      Pose pose,
      VertexConsumer consumer,
      Vector3f center,
      Vector3f right,
      Vector3f up,
      float radius,
      int r,
      int g,
      int b,
      int alpha,
      float extent) {
    for (int corner = 0; corner < 4; corner++) {
      float u = corner != 0 && corner != 3 ? extent : -extent;
      float v = corner < 2 ? -extent : extent;
      float x = u * radius;
      float y = v * radius;
      consumer.addVertex(
              pose.pose(),
              center.x + right.x * x + up.x * y,
              center.y + right.y * x + up.y * y,
              center.z + right.z * x + up.z * y)
          .setColor(r, g, b, alpha)
          .setUv(.5F + .5F * u, .5F - .5F * v)
          .setOverlay(0)
          .setLight(FULL_BRIGHT_LIGHT)
          .setNormal(0.0F, 1.0F, 0.0F);
    }
  }
}
