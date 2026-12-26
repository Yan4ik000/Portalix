package dev.portalix.client.mixin.world.snapshot;

import dev.portalix.client.world.snapshot.ChunkPaletteSnapshots;
import dev.portalix.client.world.snapshot.LocalChunkPalettes;
import dev.portalix.client.world.snapshot.PaletteSnapshot;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientboundLevelChunkPacketData.class)
abstract class PortalLocalChunkSnapshotMixin implements ChunkPaletteSnapshots {
  @Unique private @Nullable List<@Nullable PaletteSnapshot<BlockState>> portalix$palettes;

  @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("RETURN"))
  private void portalix$localSnapshots(LevelChunk chunk, CallbackInfo ci) {
    portalix$palettes = LocalChunkPalettes.capture(chunk);
  }

  @Inject(method = "<init>(Lnet/minecraft/network/RegistryFriendlyByteBuf;II)V", at = @At("RETURN"))
  private void portalix$receivedSnapshots(
      RegistryFriendlyByteBuf buffer, int x, int z, CallbackInfo ci) {
    portalix$palettes = LocalChunkPalettes.decoding();
  }

  @Override
  public @Nullable List<@Nullable PaletteSnapshot<BlockState>> portalix$palettes() {
    return portalix$palettes;
  }
}
