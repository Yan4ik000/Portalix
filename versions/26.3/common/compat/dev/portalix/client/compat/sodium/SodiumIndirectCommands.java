package dev.portalix.client.compat.sodium;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.portalix.client.render.TransientStagingAccess;
import java.util.ArrayList;
import net.caffeinemc.mods.sodium.client.gpu.device.context.VKMultiDrawContext;
import org.lwjgl.system.MemoryUtil;

public final class SodiumIndirectCommands extends VKMultiDrawContext {
  public interface Batch {
    int portalix$commandBytes();

    void portalix$writeCommands(long destination, GpuBufferSlice slice);
  }

  private final ArrayList<Batch> batches = new ArrayList<>();

  public void add(Batch batch) {
    batches.add(batch);
  }

  public void prepare(Runnable prepare) {
    try {
      prepare.run();
      if (!batches.isEmpty()) upload();
    } finally {
      batches.clear();
    }
  }

  private void upload() {
    var memory = RenderSystem.getDevice().createCommandEncoder().transientMemory();
    long blockSize = ((TransientStagingAccess) memory).portalix$stagingBlockSize();
    // Keep each region's draw contiguous and avoid dedicated allocations for oversized uploads.
    for (int first = 0; first < batches.size(); ) {
      long size = batches.get(first).portalix$commandBytes();
      int end = first + 1;
      while (end < batches.size()) {
        int next = batches.get(end).portalix$commandBytes();
        if (size + next > blockSize) break;
        size += next;
        end++;
      }
      try (var mapped =
          memory.allocateGpuMapped(size, Integer.BYTES, GpuBuffer.USAGE_INDIRECT_PARAMETERS)) {
        long address = MemoryUtil.memAddress(mapped.data());
        long offset = 0;
        while (first < end) {
          var batch = batches.get(first++);
          int bytes = batch.portalix$commandBytes();
          batch.portalix$writeCommands(address + offset, mapped.slice().slice(offset, bytes));
          offset += bytes;
        }
      }
    }
  }
}
