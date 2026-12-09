package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.portal.terrain.PortalOcclusionOpenings;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = RenderSection.class, remap = false)
abstract class SodiumPortalOcclusionMixin {
  @ModifyReturnValue(method = "getVisibilityData", at = @At("RETURN"))
  private long portalix$opening(long visibility) {
    var section = (RenderSection) (Object) this;
    return PortalOcclusionOpenings.contains(section.getPosition().asLong())
        ? BuiltSectionInfo.EMPTY.visibilityData : visibility;
  }
}
