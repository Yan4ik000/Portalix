package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.GraphicsWorkarounds;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices.Entry;

final class PortalIndexUpload extends UberGpuBuffer<Entry> {
  PortalIndexUpload() {
    this(RenderSystem.getDevice());
  }

  private PortalIndexUpload(GpuDevice device) {
    super("Portal translucent indices",
        GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, 32 * 1024 * 1024, 4,
        device, 2 * 1024 * 1024, GraphicsWorkarounds.get(device));
  }

  boolean flush() {
    var device = RenderSystem.getDevice();
    return uploadStagedAllocations(device, device.createCommandEncoder());
  }
}
