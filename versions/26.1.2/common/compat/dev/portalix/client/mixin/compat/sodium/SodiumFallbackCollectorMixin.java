package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.FallbackVisibleChunkCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = FallbackVisibleChunkCollector.class, remap = false)
abstract class SodiumFallbackCollectorMixin {
  @Shadow @Final private VisibleChunkCollector renderListCollector;

  @WrapWithCondition(
      method = "visit(III)V",
      at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/VisibleChunkCollector;visit(III)V"))
  private boolean portalix$collectDraws(VisibleChunkCollector collector, int x, int y, int z) {
    // On approach the full frustum supplies visibility and work only. prepareView builds
    // the draw lists from this tree using the narrower raster frustum.
    return !PortalSceneManager.arrivalView() || IrisShaders.shadowPass();
  }

  @WrapOperation(
      method = "visit(III)V",
      at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/storage/SectionStorage;getCurrent(III)Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;"))
  private RenderSection portalix$regionSection(
      SectionStorage sections, int x, int y, int z, Operation<RenderSection> original) {
    if (!PortalSceneManager.isPortalView() && !PortalSceneManager.limitedTerrain())
      return original.call(sections, x, y, z);
    // When collecting draws the preceding visit has already looked up the region.
    var lists = renderListCollector.getUnsortedRenderLists();
    var region = lists.isEmpty() ? null : lists.getLast().getRegion();
    if (region == null || region.getX() != x >> RenderRegion.REGION_WIDTH_SH
        || region.getY() != y >> RenderRegion.REGION_HEIGHT_SH
        || region.getZ() != z >> RenderRegion.REGION_LENGTH_SH) {
      region = ((VisibleChunkCollectorAccessor) renderListCollector).portalix$regions().getForChunk(x, y, z);
      if (region == null) return null;
    }
    // Region membership is current while Sodium defers publishing its culling lookup table.
    return ((RenderRegionAccessor) region).portalix$sections()[LocalSectionIndex.pack(x, y, z)];
  }
}
