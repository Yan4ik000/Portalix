package dev.portalix.client.compat.sodium;

import dev.portalix.client.mixin.compat.sodium.RenderRegionAccessor;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;

public final class SodiumViewCollector extends VisibleChunkCollector {
  private final ReferenceOpenHashSet<ChunkRenderList> collected = new ReferenceOpenHashSet<>();
  private final RenderRegionManager regions;
  private final int frame;
  private RenderRegion region;
  private ChunkRenderList list;

  public SodiumViewCollector(RenderRegionManager regions, int frame) {
    super(regions, frame);
    this.regions = regions;
    this.frame = frame;
  }

  @Override
  public void visit(int x, int y, int z) {
    if (region == null || region.getX() != x >> RenderRegion.REGION_WIDTH_SH
        || region.getY() != y >> RenderRegion.REGION_HEIGHT_SH
        || region.getZ() != z >> RenderRegion.REGION_LENGTH_SH) {
      region = regions.getForChunk(x, y, z);
      list = null;
      if (region == null) return;
    }
    int index =
        LocalSectionIndex.pack(
            x & (RenderRegion.REGION_WIDTH - 1),
            y & (RenderRegion.REGION_HEIGHT - 1),
            z & (RenderRegion.REGION_LENGTH - 1));
    var section = ((RenderRegionAccessor) region).portalix$sections()[index];
    // Retained visibility can outlive individual sections while unloads are published.
    if (section == null || section.isDisposed() || !SodiumTerrainSections.visible(section)) return;
    if (list == null) {
      list = region.getRenderList();
      // Preparation and raster collection can rebuild the same view in one Sodium frame.
      if (collected.add(list)) {
        list.reset(frame);
        getUnsortedRenderLists().add(list);
      }
    }
    list.add(index);
  }
}
