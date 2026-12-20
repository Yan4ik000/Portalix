package dev.portalix.client.compat.sodium;

public final class SodiumArenaCapacity {
  // Floor of 1 MiB (bytes) also ensures units >= 2 so Long.highestOneBit(units - 1) is non-zero.
  private static final long MINIMUM_CAPACITY = 1L << 20;

  private SodiumArenaCapacity() {}

  /** Rounds {@code required} up to a power-of-two multiple of one quad ({@code 4 * stride} bytes). */
  public static long calculate(long required, long nativeCapacity, int stride) {
    long alignment = 4L * stride;
    long size = Math.max(required, MINIMUM_CAPACITY);
    long units = size / alignment + (size % alignment == 0 ? 0 : 1);
    long lower = Long.highestOneBit(units - 1);
    long rounded = lower <= Long.MAX_VALUE / alignment / 2 ? lower * 2 * alignment : Long.MAX_VALUE;
    return Math.min(align(nativeCapacity, stride), rounded);
  }

  public static long align(long capacity, int stride) {
    long alignment = 4L * stride;
    return capacity - capacity % alignment;
  }
}
