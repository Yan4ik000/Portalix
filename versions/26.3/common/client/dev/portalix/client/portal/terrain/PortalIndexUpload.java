package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices.Entry;
import dev.portalix.client.render.StagingUpload;
import dev.portalix.client.render.TransientStagingAccess;

final class PortalIndexUpload extends UberGpuBuffer<Entry> {
  private static final int HEAP_SIZE = 32 * 1024 * 1024;
  private final StagingBuffer staging;

  PortalIndexUpload() {
    // Only the render thread stages sorted indices. A private, growable CPU buffer
    // keeps them independent of terrain workers without a mapped ring per view.
    this(new IndexStaging());
  }

  private PortalIndexUpload(StagingBuffer staging) {
    super("Portal translucent indices",
        GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, HEAP_SIZE, 4, staging);
    this.staging = staging;
  }

  boolean flush() {
    var device = RenderSystem.getDevice();
    try (var uploader = staging.startUploading(device.createCommandEncoder())) {
      return uploadStagedAllocations(device, uploader);
    }
  }

  @Override
  public void close() {
    try {
      super.close();
    } finally {
      staging.close();
    }
  }

  private static final class IndexStaging extends StagingBuffer.Cpu {
    IndexStaging() {
      super(HEAP_SIZE);
    }

    @Override
    protected void copyTo(CommandEncoder encoder, GpuBuffer buffer, long offset, long source, long size) {
      if (!(encoder.transientMemory() instanceof TransientStagingAccess)) {
        super.copyTo(encoder, buffer, offset, source, size);
        return;
      }
      StagingUpload.copy(encoder, buffer.slice(offset, size), getWriteBuffer().slice((int) source, (int) size));
    }
  }
}
