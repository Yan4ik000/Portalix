package dev.portalix.client.compat.sodium;

import dev.portalix.client.compat.iris.IrisShaders;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.LevelRenderer;

// Iris gives a region one shadow list shared by every camera. Sodium compares the current
// section mask and camera section with the last list to decide whether to reuse its batches.
// Keep that comparison and the resulting draw commands together for each view and pass.
public final class SodiumRegionDraws<B> {
  public interface Access {
    void portalix$invalidateView();
  }

  private final RenderRegion region;
  private final IntFunction<B> allocate;
  private final Consumer<B> clear;
  private final Consumer<B> delete;
  private final List<View<B>> views = new ArrayList<>();

  public SodiumRegionDraws(RenderRegion region, IntFunction<B> allocate, Consumer<B> clear, Consumer<B> delete) {
    this.region = region;
    this.allocate = allocate;
    this.clear = clear;
    this.delete = delete;
  }

  private record View<B>(
      LevelRenderer renderer, boolean shadow, ChunkRenderList list, Map<TerrainRenderPass, B> batches) {}

  private View<B> find(LevelRenderer renderer, boolean shadow) {
    for (int i = 0; i < views.size(); i++) {
      var view = views.get(i);
      if (view.renderer == renderer && view.shadow == shadow) return view;
    }
    return null;
  }

  private View<B> view(LevelRenderer renderer) {
    boolean shadow = IrisShaders.shadowPass();
    var view = find(renderer, shadow);
    if (view != null) return view;
    view = new View<>(renderer, shadow, new ChunkRenderList(region), new IdentityHashMap<>(3));
    views.add(view);
    return view;
  }

  public ChunkRenderList list(LevelRenderer renderer) {
    return view(renderer).list;
  }

  public B batch(LevelRenderer renderer, TerrainRenderPass pass) {
    var batches = view(renderer).batches;
    var batch = batches.get(pass);
    if (batch == null) {
      batch = allocate.apply(ModelQuadFacing.COUNT * RenderRegion.REGION_SIZE + 1);
      batches.put(pass, batch);
    }
    return batch;
  }

  public void invalidateView(LevelRenderer renderer) {
    var view = find(renderer, IrisShaders.shadowPass());
    if (view != null) view.batches.values().forEach(clear);
  }

  public void invalidateView(LevelRenderer renderer, TerrainRenderPass pass) {
    var view = find(renderer, IrisShaders.shadowPass());
    if (view == null) return;
    var batch = view.batches.get(pass);
    if (batch != null) clear.accept(batch);
  }

  public void invalidateAll() {
    for (var view : views) view.batches.values().forEach(clear);
  }

  public void invalidateAll(TerrainRenderPass pass) {
    for (var view : views) {
      var batch = view.batches.get(pass);
      if (batch != null) clear.accept(batch);
    }
  }

  public void release(LevelRenderer renderer) {
    for (int i = views.size() - 1; i >= 0; i--) {
      if (views.get(i).renderer == renderer) views.remove(i).batches.values().forEach(delete);
    }
  }

  public void close() {
    for (var view : views) view.batches.values().forEach(delete);
    views.clear();
  }
}
