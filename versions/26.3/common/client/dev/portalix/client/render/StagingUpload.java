package dev.portalix.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

public final class StagingUpload {
  private StagingUpload() {}

  public static GpuBufferSlice stage(CommandEncoder encoder, int size, Consumer<ByteBuffer> write) {
    try (var mapped = encoder.transientMemory().allocateStaging(size, 4, GpuBuffer.USAGE_COPY_SRC)) {
      write.accept(mapped.data());
      return mapped.slice();
    }
  }

  public static void copy(CommandEncoder encoder, GpuBufferSlice destination, ByteBuffer source) {
    var memory = encoder.transientMemory();
    long blockSize = ((TransientStagingAccess) memory).portalix$stagingBlockSize();
    // Oversized writes bypass the reusable blocks and can stall the driver mapping a new buffer.
    int size = source.remaining();
    for (int offset = 0; offset < size; ) {
      int length = (int) Math.min(size - offset, blockSize);
      var chunk = source.slice(source.position() + offset, length);
      var staging = memory.uploadStaging(chunk, 4, GpuBuffer.USAGE_COPY_SRC);
      encoder.copyToBuffer(staging, length == size ? destination : destination.slice(offset, length));
      offset += length;
    }
  }
}
