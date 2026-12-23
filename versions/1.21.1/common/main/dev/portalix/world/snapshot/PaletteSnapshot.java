package dev.portalix.world.snapshot;

import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainer.Strategy;

public record PaletteSnapshot<T>(PalettedContainer.Data<T> data, IdMap<T> registry) {
  public boolean read(FriendlyByteBuf buffer, IdMap<T> targetRegistry, Strategy strategy) {
    if (registry != targetRegistry
        || data.storage().getSize() != strategy.size()
        || !data.configuration().equals(strategy.getConfiguration(registry, data.storage().getBits()))) return false;
    return PalettePacket.read(buffer, data, registry, true);
  }
}
