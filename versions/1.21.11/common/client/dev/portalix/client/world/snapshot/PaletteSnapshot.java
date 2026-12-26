package dev.portalix.client.world.snapshot;

import dev.portalix.client.mixin.world.snapshot.StrategyAccessor;
import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

public record PaletteSnapshot<T>(PalettedContainer.Data<T> data, IdMap<T> registry) {
  public boolean read(FriendlyByteBuf buffer, Strategy<T> strategy) {
    if (registry != strategy.globalMap()
        || data.storage().getSize() != strategy.entryCount()
        || !data.configuration()
            .equals(
                ((StrategyAccessor) strategy)
                    .portalix$configuration(data.storage().getBits()))) return false;
    return PalettePacket.read(buffer, data, registry, false);
  }
}
