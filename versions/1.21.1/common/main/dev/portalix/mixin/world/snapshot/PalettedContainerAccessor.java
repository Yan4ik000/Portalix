package dev.portalix.mixin.world.snapshot;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PalettedContainer.class)
public interface PalettedContainerAccessor {
  @Invoker("<init>")
  static <T> PalettedContainer<T> portalix$create(
      IdMap<T> registry, PalettedContainer.Strategy strategy, PalettedContainer.Data<T> data) {
    throw new AssertionError();
  }
}
