package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.compat.minecraft.SceneTransientBlocks;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class SodiumTerrainSamplerMixin {
  // Sodium reads the block atlas sampler from the current level renderer. Iris can render
  // shadows before the portal renderer's first color pass. Only the terrain owner has
  // received the atlas sampler at that point, and it also owns its replacement on reload.
  @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target =
      "Lnet/minecraft/client/Minecraft;levelRenderer:Lnet/minecraft/client/renderer/LevelRenderer;"),
      allow = 1)
  private LevelRenderer portalix$atlasOwner(LevelRenderer renderer) {
    return ((SceneTransientBlocks) renderer).portalix$terrainOwner();
  }
}
