package dev.portalix.client.mixin.compat.sodium;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(value = ChunkTracker.class, remap = false)
public interface SodiumChunkEventsMixin {
  @Accessor("unloadQueue")
  LongSet portalix$unloadQueue();
}
