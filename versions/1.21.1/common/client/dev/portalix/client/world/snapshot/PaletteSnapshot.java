package dev.portalix.client.world.snapshot;

import java.util.ArrayList;
import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainer.Strategy;

public record PaletteSnapshot<T>(PalettedContainer.Data<T> data, IdMap<T> registry) {
  public PalettedContainer.Data<T> forReceiver(PaletteResize<T> receiver) {
    // On 1.21.1 palette copies retain their resize callback. Share the storage, but
    // bind the ID table to the receiving container before any client can copy it.
    var source = data.palette();
    if (source instanceof GlobalPalette<?>) return data;
    var entries = new ArrayList<T>(source.getSize());
    for (int id = 0; id < source.getSize(); id++) entries.add(source.valueFor(id));
    var config = data.configuration();
    var palette = config.factory().create(config.bits(), registry, receiver, entries);
    return new PalettedContainer.Data<>(config, data.storage(), palette);
  }

  public boolean read(FriendlyByteBuf buffer, IdMap<T> targetRegistry, Strategy strategy) {
    if (registry != targetRegistry
        || data.storage().getSize() != strategy.size()
        || !data.configuration().equals(strategy.getConfiguration(registry, data.storage().getBits()))) return false;
    return PalettePacket.read(buffer, data, registry, true);
  }
}
