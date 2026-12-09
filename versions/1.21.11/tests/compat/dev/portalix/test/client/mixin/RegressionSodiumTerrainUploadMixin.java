package dev.portalix.test.client.mixin;

import dev.portalix.test.client.PortalTerrainUploadProbe;
import java.util.Collection;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderRegionManager.class, remap = false)
abstract class RegressionSodiumTerrainUploadMixin {
  @Inject(method = "uploadResults(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Ljava/util/Collection;)V",
      at = @At("RETURN"))
  private void portalix$uploaded(CommandList commands, Collection<BuilderTaskOutput> results, CallbackInfo callback) {
    for (BuilderTaskOutput result : results) {
      if (!(result instanceof ChunkBuildOutput)) continue;
      var section = result.render;
      PortalTerrainUploadProbe.uploaded(SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ()));
    }
  }
}
