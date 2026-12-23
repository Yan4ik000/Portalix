package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import java.util.Collection;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumPortalIndicesMixin {
  @Shadow @Final private RenderRegionManager regions;
  @Shadow private SortedRenderLists renderLists;

  @WrapMethod(method = "renderLayer")
  private void portalix$translucent(ChunkRenderMatrices matrices, TerrainRenderPass pass,
      double x, double y, double z, Operation<Void> original) {
    if (!pass.isTranslucent() || IrisShaders.shadowPass()) {
      original.call(matrices, pass, x, y, z);
      return;
    }
    try {
      SodiumPortalIndices.prepare(regions, renderLists, x, y, z);
      original.call(matrices, pass, x, y, z);
    } finally {
      SodiumPortalIndices.finish();
    }
  }

  @ModifyArg(method = "processChunkBuildResults", index = 1, at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegionManager;uploadResults(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Ljava/util/Collection;)V"))
  private Collection<BuilderTaskOutput> portalix$uploaded(Collection<BuilderTaskOutput> results) {
    SodiumPortalIndices.uploaded(results);
    return results;
  }
}
