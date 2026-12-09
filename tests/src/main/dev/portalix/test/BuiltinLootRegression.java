package dev.portalix.test;

import static dev.portalix.test.ServerRegressionSuite.check;

import dev.portalix.item.ModItems;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

final class BuiltinLootRegression {
  private BuiltinLootRegression() {}

  static void run(RegressionWorld world) {
    verify(world, false);
    verify(world, true);
  }

  private static void verify(RegressionWorld world, boolean external) {
    var server = world.level.getServer();
    // GameTest also enables experimental packs with their own mineshaft tables.
    var vanilla = server.getPackRepository().getPack("vanilla");
    check(vanilla != null, "The vanilla datapack is unavailable");
    var packs = new ArrayList<>(TestPackResources.open(vanilla));
    if (external) {
      var location = new PackLocationInfo("external-loot-test", Component.literal("External loot"), PackSource.WORLD, Optional.empty());
      var fixture = Objects.requireNonNull(BuiltinLootRegression.class.getResource(
          "/portalix-fixtures/external-pack/pack.mcmeta"), "Missing external loot datapack");
      try {
        packs.add(new PathPackResources(location, Path.of(fixture.toURI()).getParent()));
      } catch (URISyntaxException e) {
        throw new AssertionError("Invalid external loot fixture location", e);
      }
    }
    try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs)) {
      var loaded = ReloadableServerRegistries.reload(server.registries(), List.of(), resources, Runnable::run).join();
      var table = loaded.lookupWithUpdatedTags().lookupOrThrow(Registries.LOOT_TABLE)
          .getOrThrow(BuiltInLootTables.ABANDONED_MINESHAFT).value();
      var params = new LootParams.Builder(world.level)
          .withParameter(LootContextParams.ORIGIN, world.player.position())
          .create(LootContextParamSets.CHEST);
      if (external) {
        for (int seed = 0; seed < 256; seed++) {
          var loot = table.getRandomItems(params, RandomSource.create(seed));
          check(loot.size() == 1 && loot.getFirst().is(Items.DIAMOND) && loot.getFirst().getCount() == 1,
              "Portalix modified the external mineshaft table at seed " + seed);
        }
        return;
      }
      boolean foundModule = false;
      boolean foundOrdinaryLoot = false;
      for (var stack : table.getRandomItems(params, RandomSource.create(17))) {
        check(!stack.isEmpty() && stack.getCount() <= stack.getMaxStackSize(),
            "Mineshaft chest generated an invalid item stack");
        if (stack.is(ModItems.AI_MODULE.get())) foundModule = true;
        else foundOrdinaryLoot = true;
      }
      check(foundOrdinaryLoot, "Mineshaft chest generated no ordinary loot");
      check(foundModule, "Mineshaft chest generated no AI module");
    }
  }
}
