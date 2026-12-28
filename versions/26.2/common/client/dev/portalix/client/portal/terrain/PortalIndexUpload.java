package dev.portalix.client.portal.terrain;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import dev.portalix.client.portal.terrain.PortalTranslucentIndices.Entry;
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
      var memory = encoder.transientMemory();
      if (!(memory instanceof TransientStagingAccess access)) {
        super.copyTo(encoder, buffer, offset, source, size);
        return;
      }
      long blockSize = access.portalix$stagingBlockSize();
      for (long copied = 0; copied < size; ) {
        int length = (int) Math.min(size - copied, blockSize);
        var chunk = getWriteBuffer().slice((int) (source + copied), length);
        var staging = memory.uploadStaging(chunk, 4, GpuBuffer.USAGE_COPY_SRC);
        encoder.copyToBuffer(staging, buffer.slice(offset + copied, length));
        copied += length;
      }
    }
  }
}
