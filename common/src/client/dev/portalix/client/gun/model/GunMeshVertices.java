package dev.portalix.client.gun.model;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

final class GunMeshVertices {
  final float[] values;
  long revision;

  GunMeshVertices(GunModelAsset.Group group) {
    values = new float[group.vertices().length / 14 * 8];
  }

  int count() {
    return values.length / 8;
  }

  void write(VertexConsumer out, boolean mirrored, int light) {
    for (int face = 0; face < values.length; face += 4 * 8) {
      // Reverse the winding around AC so both hands bend along the same diagonal.
      for (int corner = 0; corner < 4; corner++) {
        int vertex = mirrored && corner != 0 ? 4 - corner : corner;
        int offset = face + vertex * 8;
        out.addVertex(values[offset], values[offset + 1], values[offset + 2])
            .setColor(-1)
            .setUv(values[offset + 6], values[offset + 7])
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal(values[offset + 3], values[offset + 4], values[offset + 5]);
      }
    }
  }
}
