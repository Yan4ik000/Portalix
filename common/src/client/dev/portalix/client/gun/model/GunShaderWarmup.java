package dev.portalix.client.gun.model;

import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.item.PortalGunVariant;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.lwjgl.system.MemoryUtil;

final class GunShaderWarmup implements AutoCloseable {
  private ByteBuffer scratch;

  void upload(GunModelRenderer.PreparedGroup group, GunMeshVertices vertices, boolean world) {
    for (int pass = 0; pass < group.passCount(); pass++) {
      var type = group.pass(pass, false, world, PortalGunVariant.STANDARD);
      var format = group.gpu.upload(vertices, type);
      group.mirroredGpu.upload(vertices, type);
      if (pass != 0 || !GunVertexAbi.mutableAttributes(format)) continue;

      // Iris changes the item and lighting between the shadow, hand and icon passes.
      // Exercise both updates on the actual extended format without invalidating the GPU copy.
      int bytes = vertices.count() * format.getVertexSize();
      if (scratch == null || scratch.capacity() < bytes) {
        var replacement = MemoryUtil.memAlloc(bytes).order(ByteOrder.nativeOrder());
        MemoryUtil.memFree(scratch);
        scratch = replacement;
      }
      scratch.limit(bytes);
      GunVertexAbi.update(scratch, format, 0, 0xF000F0, 0, 1);
      GunVertexAbi.update(scratch, format, 0xF000F0, 0, 1, 1);
    }
  }

  @Override
  public void close() {
    MemoryUtil.memFree(scratch);
  }
}
