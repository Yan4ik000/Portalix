package dev.portalix.compat.minecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

public final class ChunkPositions {
  private ChunkPositions() {}

  public static int x(ChunkPos position) {
    return position.x;
  }

  public static int z(ChunkPos position) {
    return position.z;
  }

  public static long pack(ChunkPos position) {
    return position.toLong();
  }

  public static long pack(int x, int z) {
    return ChunkPos.asLong(x, z);
  }

  public static long pack(BlockPos position) {
    return ChunkPos.asLong(position);
  }

  public static ChunkPos unpack(long position) {
    return new ChunkPos(position);
  }

  public static ChunkPos containing(BlockPos position) {
    return new ChunkPos(position);
  }
}
