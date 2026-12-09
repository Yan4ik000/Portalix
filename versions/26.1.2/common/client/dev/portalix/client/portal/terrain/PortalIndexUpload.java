package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.GraphicsWorkarounds;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices.Entry;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

final class PortalIndexUpload {
  private PortalIndexUpload() {}

  static UberGpuBuffer<Entry> create(SectionRenderDispatcher dispatcher) {
    var device = RenderSystem.getDevice();
    return new UberGpuBuffer<>("Portal translucent indices",
        GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, 32 * 1024 * 1024, 4,
        device, 2 * 1024 * 1024, GraphicsWorkarounds.get(device));
  }

  static boolean flush(SectionRenderDispatcher dispatcher, UberGpuBuffer<Entry> buffer) {
    var device = RenderSystem.getDevice();
    return buffer.uploadStagedAllocations(device, device.createCommandEncoder());
  }
}
