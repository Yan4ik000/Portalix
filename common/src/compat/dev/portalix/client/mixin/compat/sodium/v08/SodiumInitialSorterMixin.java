package dev.portalix.client.mixin.compat.sodium.v08;

import dev.portalix.client.compat.sodium.SodiumSortPlanesAccess;
import dev.portalix.client.compat.sodium.v08.SodiumInitialSorterAccess;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkSortOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.Sorter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = ChunkSortOutput.class, remap = false)
abstract class SodiumInitialSorterMixin {
  @Inject(method = "setSorter", at = @At("RETURN"))
  private void portalix$seedViewSorts(Sorter sorter, CallbackInfo callback) {
    if ((Object) this instanceof ChunkBuildOutput output
        && output.translucentData instanceof DynamicData data
        && sorter instanceof SodiumInitialSorterAccess initial) {
      ((SodiumSortPlanesAccess) data).portalix$initialSort(initial.portalix$initialSort());
    }
  }
}
