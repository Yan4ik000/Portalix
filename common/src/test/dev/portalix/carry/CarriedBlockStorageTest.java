package dev.portalix.carry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class CarriedBlockStorageTest {
  @BeforeAll static void bootstrap() {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  @Test void currentSavesKeepPendingPulsesAndRejectUnknownVersions() {
    var dispenser = new CompoundTag();
    dispenser.putString("id", "minecraft:dispenser");
    int version = CarriedBlockAccess.dataVersion();
    var original = new CarriedBlock.Contents(Blocks.DISPENSER.defaultBlockState(), BlockPos.ZERO, Biomes.PLAINS,
        new UUID(0, 7), dispenser, Optional.empty(), 3, version);
    var tag = (CompoundTag) CarriedBlock.Contents.CODEC.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
    assertEquals(original, CarriedBlockStorage.decode(tag).orElseThrow());
    tag.putInt("DataVersion", version + 1);
    assertTrue(CarriedBlockStorage.decode(tag).isEmpty());
  }

  @Test void upgradesTheOriginalStateAndKeepsBothFuelTimes() {
    var state = new CompoundTag();
    state.putString("Name", "minecraft:furnace");
    var furnace = new CompoundTag();
    furnace.putString("id", "minecraft:furnace");
    furnace.putShort("BurnTime", (short) 1500);
    furnace.putInt("portalix:lit_duration", 1600);
    var legacy = new CompoundTag();
    legacy.put("State", state);
    legacy.put("BlockEntity", furnace);
    legacy.putIntArray("Origin", new int[]{5, 80, 2});
    legacy.putIntArray("Owner", new int[]{1, 2, 3, 4});
    legacy.putString("Biome", "minecraft:plains");

    var contents = CarriedBlockStorage.decode(legacy).orElseThrow();
    assertTrue(contents.state().is(Blocks.FURNACE));
    var data = CarriedBlockStorage.upgradeBlockEntity(contents.data(), contents.version());
    assertEquals(1500, timer(data, "lit_time_remaining", "BurnTime"));
    assertEquals(1600, timer(data, "lit_total_time", "portalix:lit_duration"));
    assertTrue(furnace.contains("BurnTime"));
  }

  @Test void unversionedFurnacesWithModernTimersKeepTheirDuration() {
    var furnace = new CompoundTag();
    furnace.putString("id", "minecraft:furnace");
    furnace.putInt("lit_time_remaining", 12);
    furnace.putInt("lit_total_time", 1600);
    var migrated = CarriedBlockStorage.upgradeBlockEntity(furnace, -1);
    assertEquals(12, timer(migrated, "lit_time_remaining", "BurnTime"));
    assertEquals(1600, timer(migrated, "lit_total_time", "portalix:lit_duration"));
  }

  @Test void extraDefaultsAreSafeButMissingInventorySlotsAreNot() {
    var old = new CompoundTag();
    old.putShort("BrewTime", (short) 300);
    var items = new ListTag();
    var stack = new CompoundTag();
    stack.putString("id", "minecraft:nether_wart");
    items.add(stack);
    old.put("Items", items);

    var saved = old.copy();
    saved.putInt("BrewTime", 300);
    saved.putInt("total_brew_time", 400);
    assertTrue(CarriedBlockStorage.preserved(old.copy(), saved));
    saved.put("Items", new ListTag());
    assertFalse(CarriedBlockStorage.preserved(old.copy(), saved));
  }

  private static int timer(CompoundTag tag, String current, String legacy) {
    return Codec.INT.parse(NbtOps.INSTANCE, tag.get(tag.contains(current) ? current : legacy)).getOrThrow();
  }
}
