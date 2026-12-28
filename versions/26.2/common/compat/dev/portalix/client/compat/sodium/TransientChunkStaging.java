package dev.portalix.client.compat.sodium;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.render.StagingUpload;
import dev.portalix.client.render.TransientStagingAccess;
import java.nio.ByteBuffer;
import java.util.Comparator;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;

final class TransientChunkStaging {
  record IndexUpdate(SodiumIndexAllocation allocation, byte[] indices) {
    long offset() {
      return allocation.getOffset() * Integer.BYTES;
    }
  }

  private TransientChunkStaging() {}

  static void upload(RenderRegion region, List<IndexUpdate> updates) {
    var destination = region.getResources().getIndexBuffer();
    // Each visible section writes its own allocation once. Adjacent ranges can share a copy.
    updates.sort(Comparator.comparingLong(IndexUpdate::offset));
    long remaining = 0;
    for (var update : updates) remaining += update.indices.length;
    var encoder = RenderSystem.getDevice().createCommandEncoder();
    long blockSize = ((TransientStagingAccess) encoder.transientMemory()).portalix$stagingBlockSize();
    int first = 0;
    int position = 0;
    while (remaining > 0) {
      int size = Math.toIntExact(Math.min(remaining, blockSize));
      int start = first;
      int startPosition = position;
      var source = StagingUpload.stage(encoder, size, data -> write(data, size, updates, start, startPosition));
      long readOffset = 0;
      long offset = -1;
      long length = 0;
      for (int copied = 0; copied < size; ) {
        var update = updates.get(first);
        long writeOffset = update.offset() + position;
        int part = Math.min(update.indices.length - position, size - copied);
        if (length != 0 && writeOffset != offset + length) {
          encoder.copyToBuffer(source.slice(readOffset, length), destination.slice(offset, length));
          readOffset += length;
          length = 0;
        }
        if (length == 0) offset = writeOffset;
        length += part;
        copied += part;
        position += part;
        if (position == update.indices.length) {
          first++;
          position = 0;
        }
      }
      encoder.copyToBuffer(source.slice(readOffset, length), destination.slice(offset, length));
      remaining -= size;
    }
  }

  private static void write(ByteBuffer data, int size, List<IndexUpdate> updates, int index, int readPosition) {
    for (int written = 0; written < size; ) {
      byte[] indices = updates.get(index).indices;
      int length = Math.min(indices.length - readPosition, size - written);
      data.put(written, indices, readPosition, length);
      written += length;
      readPosition += length;
      if (readPosition == indices.length) {
        index++;
        readPosition = 0;
      }
    }
  }
}
