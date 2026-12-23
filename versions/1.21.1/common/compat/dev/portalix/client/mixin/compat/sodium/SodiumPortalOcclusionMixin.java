package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import dev.portalix.client.compat.sodium.SodiumTerrainIntegration;
import dev.portalix.client.portal.terrain.PortalOcclusionOpenings;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderSection.class, remap = false)
abstract class SodiumPortalOcclusionMixin {
  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$delete(CallbackInfo ci) {
    var section = (RenderSection) (Object) this;
    SodiumTerrainIntegration.graphChanged(section.getChunkX(), section.getChunkZ());
    SodiumPortalIndices.remove(section);
  }

  @ModifyReturnValue(method = "setInfo", at = @At("RETURN"))
  private boolean portalix$invalidate(boolean changed) {
    if (changed) {
      var section = (RenderSection) (Object) this;
      SodiumTerrainIntegration.graphChanged(section.getChunkX(), section.getChunkZ());
    }
    return changed;
  }

  @Inject(method = "setLastVisibleFrame", at = @At("HEAD"))
  private void portalix$stamp(CallbackInfo ci) {
    SodiumTerrainIntegration.stamp((RenderSection) (Object) this);
  }

  @ModifyReturnValue(method = "getVisibilityData", at = @At("RETURN"))
  private long portalix$opening(long visibility) {
    var section = (RenderSection) (Object) this;
    long pos = SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ());
    return PortalOcclusionOpenings.contains(pos)
        ? BuiltSectionInfo.EMPTY.visibilityData : visibility;
  }
}
