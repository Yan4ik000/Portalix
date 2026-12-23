package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.sodium.SodiumLegacyIndices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class SodiumLegacyIndicesMixin {
  @ModifyExpressionValue(method = "addIndexedDrawCommands", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/data/SectionRenderDataUnsafe;getBaseElement(J)J"))
  private static long portalix$viewOffset(long original, @Local(argsOnly = true) long mesh) {
    return SodiumLegacyIndices.offset(mesh, original);
  }
}
