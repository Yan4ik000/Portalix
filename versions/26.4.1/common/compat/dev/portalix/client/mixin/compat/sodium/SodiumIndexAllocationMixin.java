package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumIndexAllocation;
import net.caffeinemc.mods.sodium.client.gpu.arena.BufferSegment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(value = BufferSegment.class, remap = false)
interface SodiumIndexAllocationMixin extends SodiumIndexAllocation {}
