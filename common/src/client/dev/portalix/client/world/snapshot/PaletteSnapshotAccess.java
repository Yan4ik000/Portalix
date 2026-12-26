package dev.portalix.client.world.snapshot;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jspecify.annotations.Nullable;

public interface PaletteSnapshotAccess<T> {
  @Nullable PalettedContainerRO<T> portalix$readOnly();

  @Nullable PaletteSnapshot<T> portalix$packetSnapshot();

  boolean portalix$readSnapshot(FriendlyByteBuf buffer, PaletteSnapshot<T> snapshot);
}
