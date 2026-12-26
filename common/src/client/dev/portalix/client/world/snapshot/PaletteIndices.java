package dev.portalix.client.world.snapshot;

import java.util.Objects;
import net.minecraft.util.BitStorage;

final class PaletteIndices {
  private PaletteIndices() {}

  static long[] translate(BitStorage storage, int[] ids, int bits, int size) {
    Objects.checkFromIndexSize(0, size, storage.getSize());
    int perWord = Long.SIZE / bits;
    long[] packed = new long[(size + perWord - 1) / perWord];
    int sourceBits = storage.getBits();
    if (sourceBits == 0) return packed;
    int sourcePerWord = Long.SIZE / sourceBits;
    long mask = (1L << sourceBits) - 1;
    long[] source = storage.getRaw();
    if (sourceBits == bits) {
      int xor = -1;
      for (int id = 0; id < ids.length; id++) {
        if (ids[id] == 0) continue;
        int difference = id ^ (ids[id] - 1);
        if (xor < 0) xor = difference;
        else if (xor != difference) {
          xor = -1;
          break;
        }
      }
      if (xor >= 0) {
        long repeated = 0;
        for (int entry = 0; entry < perWord; entry++) repeated |= (long) xor << (entry * bits);
        long used = -1L >>> (Long.SIZE - perWord * bits);
        for (int word = 0; word < packed.length; word++)
          packed[word] = (source[word] ^ repeated) & used;
        int tail = size % perWord;
        if (tail != 0) packed[packed.length - 1] &= -1L >>> (Long.SIZE - tail * bits);
        return packed;
      }
    }
    int sourceWord = 0, remaining = 0;
    long input = 0;
    for (int word = 0, index = 0; word < packed.length; word++) {
      int count = Math.min(perWord, size - index);
      long output = 0;
      for (int entry = 0; entry < count; entry++, index++) {
        if (remaining == 0) {
          input = source[sourceWord++];
          remaining = sourcePerWord;
        }
        output |= (long) (ids[(int) (input & mask)] - 1) << (entry * bits);
        input >>>= sourceBits;
        remaining--;
      }
      packed[word] = output;
    }
    return packed;
  }
}
