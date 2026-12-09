package dev.portalix.client.mixin.compat.sodium.v090;

import dev.portalix.client.compat.sodium.SodiumTerrainSections;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumMappedSectionsMixin implements SodiumTerrainSections {
  @Shadow @Final private Long2ReferenceMap<RenderSection> sectionByPosition;

  @Override
  public RenderSection portalix$section(long position) {
    return sectionByPosition.get(position);
  }
}
