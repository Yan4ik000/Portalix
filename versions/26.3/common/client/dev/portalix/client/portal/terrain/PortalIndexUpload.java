package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.portalix.client.mixin.terrain.SectionRenderDispatcherAccessor;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices.Entry;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

final class PortalIndexUpload {
  private PortalIndexUpload() {}

  static UberGpuBuffer<Entry> create(SectionRenderDispatcher dispatcher) {
    var staging = ((SectionRenderDispatcherAccessor) dispatcher).portalix$stagingBuffer();
    return new UberGpuBuffer<>("Portal translucent indices",
        GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, 32 * 1024 * 1024, 4, staging);
  }

  static boolean flush(SectionRenderDispatcher dispatcher, UberGpuBuffer<Entry> buffer) {
    var device = RenderSystem.getDevice();
    var staging = ((SectionRenderDispatcherAccessor) dispatcher).portalix$stagingBuffer();
    try (var uploader = staging.startUploading(device.createCommandEncoder())) {
      return buffer.uploadStagedAllocations(device, uploader);
    }
  }
}
