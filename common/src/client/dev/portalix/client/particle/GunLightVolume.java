package dev.portalix.client.particle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.render.ParticleGeometry;
import org.joml.Vector3f;

final class GunLightVolume {
  private static final int SLICES = 16;
  private static final float[] DEPTHS = new float[SLICES];

  static {
    // Equal-energy samples of a bell-shaped density matching the bright part of particle_glow_05.
    for (int i = 0; i < SLICES; i++) {
      double p = (i + .5) / SLICES;
      DEPTHS[i] = (float) (.1 * Math.log(p / (1 - p)));
    }
  }

  private GunLightVolume() {}

  static void draw(
      PoseStack.Pose pose, VertexConsumer vertices, Vector3f center, Vector3f right, Vector3f up,
      Vector3f depth, float radius, int red, int green, int blue, int alpha) {
    var point = new Vector3f();
    int emitted = 0;
    for (int i = 0; i < SLICES; i++) {
      // Round the accumulated opacity so even a fading particle retains its original total.
      int total = ((i + 1) * alpha + SLICES / 2) / SLICES;
      if (total == emitted) continue;
      point.set(center).fma(DEPTHS[i] * radius, depth);
      // Skip the nearly transparent margins without stretching the glow texture.
      ParticleGeometry.sprite(
          pose, vertices, point, right, up, radius, red, green, blue, total - emitted, .625F);
      emitted = total;
    }
  }
}
