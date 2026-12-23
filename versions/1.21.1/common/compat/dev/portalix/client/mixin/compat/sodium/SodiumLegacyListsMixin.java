package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.sodium.SodiumVisibility;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector", remap = false)
abstract class SodiumLegacyListsMixin implements SodiumVisibility.DrawCollector {
  @Unique private SodiumVisibility.DrawLists portalix$lists;

  @Override
  public void portalix$useLists(SodiumVisibility.DrawLists lists) {
    portalix$lists = lists;
  }

  // Only skip geometry collection. Pending rebuilds, animation and upload readiness
  // must still be checked in the current frame, even when visibility is unchanged.
  @ModifyExpressionValue(method = "visit", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;getFlags()I"))
  private int portalix$collectGeometry(int flags) {
    return portalix$lists != null && portalix$lists.sorted() != null ? 0 : flags;
  }

  @ModifyExpressionValue(method = "visit", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getRenderList()Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/ChunkRenderList;"))
  private ChunkRenderList portalix$isolate(ChunkRenderList shared) {
    return portalix$lists == null ? shared : portalix$lists.isolate(shared);
  }

  @WrapMethod(method = "createRenderLists")
  private SortedRenderLists portalix$sort(Viewport viewport, Operation<SortedRenderLists> original) {
    if (portalix$lists == null) return original.call(viewport);
    if (portalix$lists.sorted() == null) portalix$lists.finish(original.call(viewport));
    return portalix$lists.sorted();
  }
}
