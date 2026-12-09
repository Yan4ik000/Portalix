package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumIndexAllocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {
    "net.caffeinemc.mods.sodium.client.gl.arena.BufferSegment",
    "net.caffeinemc.mods.sodium.client.gl.arena.GlBufferSegment"
}, remap = false)
interface SodiumIndexAllocationMixin extends SodiumIndexAllocation {}
