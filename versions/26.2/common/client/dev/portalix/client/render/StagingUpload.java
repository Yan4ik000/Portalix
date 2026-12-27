package dev.portalix.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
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
}
