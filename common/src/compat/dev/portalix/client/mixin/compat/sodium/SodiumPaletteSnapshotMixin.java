package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.world.snapshot.PaletteSnapshotAccess;
import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(value = ClonedChunkSection.class, remap = false)
abstract class SodiumPaletteSnapshotMixin {
  @ModifyArg(method = "<init>", index = 0, require = 2, allow = 2,
      at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/world/PalettedContainerROExtension;clone"))
  @SuppressWarnings("unchecked")
  private static <T> PalettedContainerRO<T> portalix$retainedSection(
      PalettedContainerRO<T> palette, @Local(argsOnly = true) LevelChunk chunk) {
    // Only the owning thread can publish a view. Async mesh builders keep Sodium's copy.
    if (palette != null && palette.getClass() == PalettedContainer.class
        && Minecraft.getInstance().isSameThread()
        && chunk.getLevel().getChunkSource() instanceof MinecraftPortalChunks.Access access
        && access.portalix$chunks().retained(chunk)) {
      var view = ((PaletteSnapshotAccess<T>) palette).portalix$readOnly();
      if (view != null) return view;
    }
    return palette;
  }
}
