package dev.portalix.client.carry;

import com.google.common.collect.MapMaker;
import dev.portalix.carry.CarriedBlock;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;

record CarriedBlockTint(BlockPos origin, Biome biome, int grass, int foliage) {
  // Entity.equals uses the numeric ID, which can be reused after a world change.
  private static final Map<CarriedBlock, CarriedBlockTint> tints = new MapMaker().weakKeys().makeMap();

  static CarriedBlockTint of(CarriedBlock block) {
    return tints.computeIfAbsent(block, CarriedBlockTint::capture);
  }

  private static CarriedBlockTint capture(CarriedBlock block) {
    var level = (ClientLevel) block.level();
    BlockPos origin = block.origin();
    // Capture the client's biome blend before the source chunk can leave view.
    if (level.hasChunkAt(origin)) {
      return new CarriedBlockTint(origin, level.getBiome(origin).value(),
          BiomeColors.getAverageGrassColor(level, origin), BiomeColors.getAverageFoliageColor(level, origin));
    }
    // A spectator can start tracking the block on the far side of a portal.
    var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
    // The source biome may have disappeared in a data pack update while the block was saved.
    Biome biome = biomes.get(block.originBiome()).map(holder -> holder.value())
        .orElseGet(() -> level.getBiome(block.blockPosition()).value());
    return new CarriedBlockTint(origin, biome,
        biome.getGrassColor(origin.getX(), origin.getZ()), biome.getFoliageColor());
  }

  int color(ColorResolver resolver) {
    if (resolver == BiomeColors.GRASS_COLOR_RESOLVER) return grass;
    if (resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER) return foliage;
    return resolver.getColor(biome, origin.getX(), origin.getZ());
  }
}
