package dev.portalix.client.mixin.compat.sodium.v090;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicTopoData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.TranslucentData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.CameraMovement;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.SortTriggering;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(value = SortTriggering.class, remap = false)
abstract class SodiumViewTriggersMixin {
  // Each portal camera owns its triggers; Sodium still owns data integration and counters.
  @WrapOperation(
      method = {"integrateTranslucentData", "removeSection", "applyTopoSortingTriggerChanges"},
      at = {
        @At(value = "INVOKE", target =
            "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/GFNITriggers;removeSection(JLnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/TranslucentData;)V"),
        @At(value = "INVOKE", target =
            "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/DirectTriggers;removeSection(JLnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/TranslucentData;)V")
      })
  private void portalix$viewRemoval(
      @Coerce Object triggers, long position, TranslucentData data, Operation<Void> original) {}

  @WrapOperation(method = "integrateTranslucentData", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/GFNITriggers;integrateSection(Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/SortTriggering;Lnet/minecraft/core/SectionPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicData;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/CameraMovement;)V"))
  private void portalix$viewPlanes(@Coerce Object triggers, SortTriggering owner, SectionPos position,
      DynamicData data, CameraMovement movement, Operation<Void> original) {
    data.discardGeometryPlanes();
  }

  @WrapOperation(
      method = {"integrateTranslucentData", "applyTopoSortingTriggerChanges"},
      at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/DirectTriggers;integrateSection(Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/SortTriggering;Lnet/minecraft/core/SectionPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/data/DynamicTopoData;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/trigger/CameraMovement;)V"))
  private void portalix$viewDirectTriggers(
      @Coerce Object triggers, SortTriggering owner, SectionPos position,
      DynamicTopoData data, CameraMovement movement, Operation<Void> original) {}
}
