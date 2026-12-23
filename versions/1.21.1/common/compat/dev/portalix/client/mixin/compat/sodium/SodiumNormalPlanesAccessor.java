package dev.portalix.client.mixin.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.NormalPlanes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = NormalPlanes.class, remap = false)
public interface SodiumNormalPlanesAccessor {
  @Accessor("relativeDistances")
  float[] portalix$distances();
}
