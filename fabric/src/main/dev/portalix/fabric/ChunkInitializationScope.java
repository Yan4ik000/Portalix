package dev.portalix.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

public interface ChunkInitializationScope {
  void portalix$withInitializingChunk(LevelChunk chunk, Runnable action);

  static void run(LevelChunk chunk, Runnable action) {
    if (chunk.getLevel() instanceof ServerLevel level && level.getServer().isSameThread())
      ((ChunkInitializationScope) level.getChunkSource()).portalix$withInitializingChunk(chunk, action);
    else action.run();
  }
}
