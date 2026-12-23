package dev.portalix.client.mixin.compat.sodium.v08;

import net.caffeinemc.mods.sodium.client.gl.arena.GlBufferArena;
import net.caffeinemc.mods.sodium.client.gl.arena.staging.StagingBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(value = GlBufferArena.class, remap = false)
public interface BufferArenaAccessor {
  @Accessor("stagingBuffer")
  StagingBuffer portalix$staging();
}
