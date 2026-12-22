package dev.portalix.client.particle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.render.BillboardOrientation;
import dev.portalix.client.render.ParticleGeometry;
import org.joml.Vector3f;

final class GunCoreGlow {
  // One glass radius in model space, independent of recoil and viewing angle.
  private static final float FADE_LENGTH = 1.32F;
  private final BillboardOrientation facing;
  private final Vector3f side = new Vector3f();
  private final Vector3f along = new Vector3f();
  private final Vector3f start = new Vector3f();
  private final Vector3f end = new Vector3f();

  GunCoreGlow(BillboardOrientation facing) {
    this.facing = facing;
  }

  void draw(
      PoseStack.Pose pose, VertexConsumer vertices, Vector3f center, Vector3f offset,
      float radius, int red, int green, int blue, int alpha) {
    float distance = offset.length();
    if (alpha == 0 || distance == 0) return;
    facing.along(center, offset, side, along);
    float reach = radius * along.dot(offset) / distance;
    if (reach <= 0 || distance - reach >= FADE_LENGTH) {
      ParticleGeometry.sprite(pose, vertices, center, side, along, radius, red, green, blue,
          Math.round(alpha * Math.min(1, distance / FADE_LENGTH)));
      return;
    }

    // Clip each sprite to the same fade interval, keeping its original texture coordinates.
    float from = Math.max(0, distance - reach);
    float to = Math.min(FADE_LENGTH, distance + reach);
    float low = (from - distance) / reach;
    float high = (to - distance) / reach;
    start.set(center).fma(low * radius, along);
    end.set(center).fma(high * radius, along);
    ParticleGeometry.strip(pose, vertices, start, end, side, side, radius, radius,
        .5F - .5F * low, .5F - .5F * high, red, green, blue,
        Math.round(alpha * from / FADE_LENGTH), Math.round(alpha * to / FADE_LENGTH));
    if (to < distance + reach) {
      start.set(center).fma(radius, along);
      ParticleGeometry.strip(pose, vertices, end, start, side, side, radius, radius,
          .5F - .5F * high, 0, red, green, blue, alpha, alpha);
    }
  }
}
