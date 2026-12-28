package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumInitialSorterAccess;
import dev.portalix.client.compat.sodium.SodiumSortPlanesAccess;
import java.util.function.BiConsumer;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicSorter;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.Sorter;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.TranslucentData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.SortTriggering;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = SortTriggering.class, remap = false)
abstract class SodiumViewTriggersMixin {
  @Inject(method = "integrateTranslucentData", at = @At("HEAD"))
  private void portalix$viewData(
      TranslucentData previous, TranslucentData next, Sorter sorter,
      Vector3dc camera, BiConsumer<Long, Boolean> callback, CallbackInfo ci) {
    if (next instanceof DynamicData dynamic
        && sorter instanceof SodiumInitialSorterAccess initial) {
      var order = initial.portalix$initialSort();
      if (order != null) ((SodiumSortPlanesAccess) dynamic).portalix$initialSort(order);
    }
    if (previous != next && next instanceof DynamicData dynamic)
      ((SodiumSortPlanesAccess) dynamic)
          .portalix$retainSortPlanes(((DynamicSorter) sorter).getGeometryPlanes());
  }
}
