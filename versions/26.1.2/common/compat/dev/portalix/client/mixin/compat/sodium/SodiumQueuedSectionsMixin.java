package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumColumnRetirement;
import dev.portalix.client.compat.sodium.SodiumTerrainSections;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumQueuedSectionsMixin implements SodiumTerrainSections {
  @Shadow @Final private SectionStorage renderSections;

  @Override
  public RenderSection portalix$section(long position) {
    return renderSections.getConsistent(position);
  }

  @Override
  public void portalix$finishRead() {
    renderSections.endSafeReadPhase();
  }

  @Override
  public SodiumColumnRetirement portalix$queuedStorage() {
    return renderSections instanceof SodiumColumnRetirement storage ? storage : null;
  }
}
