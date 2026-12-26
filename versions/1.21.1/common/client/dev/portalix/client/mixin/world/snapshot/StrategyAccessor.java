package dev.portalix.client.mixin.world.snapshot;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PalettedContainer.Strategy.class)
public interface StrategyAccessor {
  @Invoker("calculateBitsForSerialization")
  int portalix$bits(IdMap<?> registry, int size);
}
