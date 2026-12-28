package dev.portalix.carry;

import com.mojang.datafixers.DSL;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

final class CarriedBlockStorage {
  // The initial carry format was written without a version, starting with 1.21.1.
  private static final int FIRST_VERSION = 3955;
  private static final String LIT_DURATION = "portalix:lit_duration";
  private static final List<String> TIMERS = List.of("lit_time_remaining", "lit_total_time",
      "cooking_time_spent", "cooking_total_time", "BrewTime", "Fuel");
  static final Codec<Tag> RAW = Codec.PASSTHROUGH.xmap(
      data -> data.convert(NbtOps.INSTANCE).getValue(), tag -> new Dynamic<>(NbtOps.INSTANCE, tag));

  private CarriedBlockStorage() {}

  static Optional<CarriedBlock.Contents> decode(Tag input) {
    if (!(input instanceof CompoundTag tag)) return Optional.empty();
    int from = tag.contains("DataVersion")
        ? Codec.INT.parse(NbtOps.INSTANCE, tag.get("DataVersion")).result().orElse(0) : FIRST_VERSION;
    if (from < FIRST_VERSION || from > CarriedBlockAccess.dataVersion()) return Optional.empty();
    if (from < CarriedBlockAccess.dataVersion()) {
      tag = tag.copy();
      upgradeState(tag, from);
      if (tag.get("Second") instanceof CompoundTag second) upgradeState(second, from);
    }
    return CarriedBlock.Contents.CODEC.parse(NbtOps.INSTANCE, tag).result();
  }

  private static void upgradeState(CompoundTag part, int from) {
    if (part.get("State") instanceof CompoundTag state)
      part.put("State", update(References.BLOCK_STATE, state, from));
  }

  static CompoundTag upgradeBlockEntity(CompoundTag data, int version) {
    int from = version < 0 ? FIRST_VERSION : version;
    if (from == CarriedBlockAccess.dataVersion()) return data;
    var upgraded = (CompoundTag) update(References.BLOCK_ENTITY, data.copy(), from);
    if (data.contains(LIT_DURATION) && upgraded.contains("lit_time_remaining")) {
      // The vanilla fix may leave the old timer fields alongside their renamed copies.
      upgraded.remove("BurnTime");
      upgraded.remove("CookTime");
      upgraded.remove("CookTimeTotal");
      upgraded.put("lit_total_time", data.get(LIT_DURATION));
      upgraded.remove(LIT_DURATION);
    } else if (version < 0 && data.contains("lit_total_time")) {
      // Later unversioned saves already have both timers. Running the old furnace fix
      // to upgrade their items would overwrite the duration with the remaining fuel.
      upgraded.put("lit_total_time", data.get("lit_total_time"));
    }
    return upgraded;
  }

  static boolean preserved(CompoundTag expected, CompoundTag saved) {
    // Furnace and brewing timers changed numeric widths between loaders and versions.
    // New defaults may be added, but every saved field and the complete item list must survive.
    for (var key : TIMERS) {
      if (!expected.contains(key) || !saved.contains(key)) continue;
      var before = NbtOps.INSTANCE.getNumberValue(expected.get(key)).result();
      var after = NbtOps.INSTANCE.getNumberValue(saved.get(key)).result();
      if (before.isPresent() && after.isPresent() && before.get().doubleValue() == after.get().doubleValue())
        expected.put(key, saved.get(key));
    }
    return NbtUtils.compareNbt(expected, saved, false);
  }

  private static Tag update(DSL.TypeReference type, CompoundTag tag, int from) {
    return DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, tag),
        from, CarriedBlockAccess.dataVersion()).getValue();
  }
}
