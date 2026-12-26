package dev.portalix.client.world.snapshot;

import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

final class PalettePacket {
  private PalettePacket() {}

  static <T> boolean read(FriendlyByteBuf buffer, PalettedContainer.Data<T> data,
      IdMap<T> registry, boolean lengthPrefixedStorage) {
    int start = buffer.readerIndex();
    if (matches(buffer, data, registry, lengthPrefixedStorage)) return true;
    buffer.readerIndex(start);
    return false;
  }

  private static <T> boolean matches(FriendlyByteBuf buffer, PalettedContainer.Data<T> data,
      IdMap<T> registry, boolean lengthPrefixedStorage) {
    if (!buffer.isReadable() || buffer.readUnsignedByte() != data.storage().getBits()) return false;
    var palette = data.palette();
    if (palette instanceof SingleValuePalette<?>) {
      if (!matchesVarInt(buffer, registry.getId(palette.valueFor(0)))) return false;
    } else if (!(palette instanceof GlobalPalette<?>)) {
      // Replacement palettes such as Lithium's use the same local ID table.
      // Validate the actual serialized order independently of its backing class.
      int size = palette.getSize();
      if (!matchesVarInt(buffer, size)) return false;
      for (int index = 0; index < size; index++)
        if (!matchesVarInt(buffer, registry.getId(palette.valueFor(index)))) return false;
    }
    long[] storage = data.storage().getRaw();
    if (lengthPrefixedStorage && !matchesVarInt(buffer, storage.length)) return false;
    if (!buffer.isReadable(storage.length * Long.BYTES)) return false;
    for (long value : storage) if (buffer.readLong() != value) return false;
    return true;
  }

  // Compare expected bytes without interpreting an unknown palette's bytes as a VarInt.
  private static boolean matchesVarInt(FriendlyByteBuf buffer, int value) {
    if (value < 0) return false;
    while (value >= 128) {
      if (!buffer.isReadable() || buffer.readUnsignedByte() != ((value & 127) | 128)) return false;
      value >>>= 7;
    }
    return buffer.isReadable() && buffer.readUnsignedByte() == value;
  }
}
