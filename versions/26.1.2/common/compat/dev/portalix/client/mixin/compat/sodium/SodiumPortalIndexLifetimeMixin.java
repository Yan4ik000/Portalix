package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.compat.sodium.SharedSodiumTerrain;
import dev.portalix.client.compat.sodium.SodiumDynamicSections;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
abstract class SodiumPortalIndexLifetimeMixin {
  @Inject(method = "removeSection", at = @At("HEAD"))
  private void portalix$remove(RenderSection section, CallbackInfo ci) {
    ((SodiumDynamicSections) this).portalix$dynamicSection(section.getSectionIndex(), false);
    if (!SharedSodiumTerrain.geometryReleased(section)) SodiumPortalIndices.remove(section);
  }

  @ModifyExpressionValue(
      method = "removeSection",
      at = @At(value = "FIELD", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;sectionRenderData:Ljava/util/Map;"),
      require = 1, allow = 1)
  private Map<TerrainRenderPass, SectionRenderDataStorage> portalix$remainingGeometry(
      Map<TerrainRenderPass, SectionRenderDataStorage> data, RenderSection section) {
    return SharedSodiumTerrain.geometryReleased(section) ? Map.of() : data;
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$delete(CallbackInfo ci) {
    SodiumPortalIndices.remove((RenderRegion) (Object) this);
  }
}
