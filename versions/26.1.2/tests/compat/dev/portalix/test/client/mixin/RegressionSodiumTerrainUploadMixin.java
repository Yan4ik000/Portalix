package dev.portalix.test.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.test.client.PortalTerrainUploadProbe;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = RenderRegionManager.class, remap = false)
abstract class RegressionSodiumTerrainUploadMixin {
  @WrapOperation(method = "uploadResults*", at = @At(value = "INVOKE",
      target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;isDisposed()Z"), allow = 1)
  private boolean portalix$upload(RenderSection section, Operation<Boolean> original, @Local BuilderTaskOutput result) {
    boolean disposed = original.call(section);
    if (!disposed && result instanceof ChunkBuildOutput)
      PortalTerrainUploadProbe.uploaded(SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ()));
    return disposed;
  }
}
