package dev.portalix.client.compat.sodium.v08;

import java.util.IdentityHashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;

public final class SodiumRegionView {
  private final ChunkRenderList list;
  private final Map<TerrainRenderPass, MultiDrawBatch> batches = new IdentityHashMap<>();

  public SodiumRegionView(RenderRegion region) {
    list = new ChunkRenderList(region);
  }

  public ChunkRenderList list() {
    return list;
  }

  public MultiDrawBatch batch(TerrainRenderPass pass) {
    return batches.computeIfAbsent(pass,
        ignored -> new MultiDrawBatch(ModelQuadFacing.COUNT * RenderRegion.REGION_SIZE + 1));
  }

  public void invalidate() {
    batches.values().forEach(MultiDrawBatch::clear);
  }

  public void invalidate(TerrainRenderPass pass) {
    var batch = batches.get(pass);
    if (batch != null) batch.clear();
  }

  public void close() {
    batches.values().forEach(MultiDrawBatch::delete);
  }
}
