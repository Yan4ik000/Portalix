package dev.portalix.client.world.snapshot;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.PalettedContainer.Strategy;

public final class PaletteReadView<T> implements PalettedContainerRO<T> {
  private final PalettedContainer.Data<T> data;
  private final IdMap<T> registry;
  private final Strategy strategy;

  public PaletteReadView(PalettedContainer.Data<T> data, IdMap<T> registry, Strategy strategy) {
    this.data = data;
    this.registry = registry;
    this.strategy = strategy;
  }

  public boolean isViewOf(PalettedContainer.Data<T> candidate) {
    return data == candidate;
  }

  int entryCount() {
    return strategy.size();
  }

  int index(int x, int y, int z) {
    return strategy.getIndex(x, y, z);
  }

  @Override
  public T get(int x, int y, int z) {
    return data.palette().valueFor(data.storage().get(index(x, y, z)));
  }

  @Override
  public void getAll(Consumer<T> consumer) {
    IntSet present = new IntArraySet();
    data.storage().getAll(present::add);
    present.forEach(index -> consumer.accept(data.palette().valueFor(index)));
  }

  @Override
  public void write(FriendlyByteBuf buffer) {
    data.write(buffer);
  }

  @Override
  public int getSerializedSize() {
    return data.getSerializedSize();
  }

  @Override
  public boolean maybeHas(Predicate<T> predicate) {
    return data.palette().maybeHas(predicate);
  }

  @Override
  public void count(PalettedContainer.CountConsumer<T> output) {
    var palette = data.palette();
    if (palette.getSize() == 1) {
      output.accept(palette.valueFor(0), data.storage().getSize());
      return;
    }
    var counts = new Int2IntOpenHashMap();
    data.storage().getAll(index -> counts.addTo(index, 1));
    counts
        .int2IntEntrySet()
        .forEach(entry -> output.accept(palette.valueFor(entry.getIntKey()), entry.getIntValue()));
  }

  @Override
  public PalettedContainer<T> recreate() {
    return new PalettedContainer<>(registry, data.palette().valueFor(0), strategy);
  }

  @Override
  public PackedData<T> pack(IdMap<T> ids, Strategy targetStrategy) {
    return PalettePacking.pack(data, ids, targetStrategy);
  }
}
