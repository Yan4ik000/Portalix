package dev.portalix.compat.minecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

public final class ChunkPositions {
  private ChunkPositions() {}

  public static int x(ChunkPos position) {
    return position.x();
  }

  public static int z(ChunkPos position) {
    return position.z();
  }

  public static long pack(ChunkPos position) {
    return position.pack();
  }

  public static long pack(int x, int z) {
    return ChunkPos.pack(x, z);
  }

  public static long pack(BlockPos position) {
    return ChunkPos.pack(position);
  }

  public static ChunkPos unpack(long position) {
    return ChunkPos.unpack(position);
  }

  public static ChunkPos containing(BlockPos position) {
    return ChunkPos.containing(position);
  }
}
