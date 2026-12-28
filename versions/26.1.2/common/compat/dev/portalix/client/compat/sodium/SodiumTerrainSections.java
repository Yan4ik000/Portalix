package dev.portalix.client.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionFlags;

public interface SodiumTerrainSections {
  RenderSection portalix$section(long position);

  default void portalix$finishRead() {}

  default SodiumColumnRetirement portalix$queuedStorage() {
    return null;
  }

  static boolean visible(RenderSection section) {
    int flags = section.getRegion().getSectionFlags(section.getSectionIndex());
    return (flags & RenderSectionFlags.MASK_NEEDS_RENDER) != 0;
  }
}
