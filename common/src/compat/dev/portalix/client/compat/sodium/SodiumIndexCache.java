package dev.portalix.client.compat.sodium;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;

public final class SodiumIndexCache<E extends SodiumIndexSort<?>> {
  private final Map<LevelRenderer, View> views = new IdentityHashMap<>();
  private final Function<DynamicData, E> create;
  private final Consumer<RenderRegion> invalidateView;
  private long revision;

  public SodiumIndexCache(Function<DynamicData, E> create, Consumer<RenderRegion> invalidateView) {
    this.create = create;
    this.invalidateView = invalidateView;
  }

  public View view(LevelRenderer renderer) {
    return views.computeIfAbsent(renderer, ignored -> new View());
  }

  public E get(LevelRenderer renderer, RenderSection section) {
    var view = views.get(renderer);
    return view == null ? null : view.entries.get(section);
  }

  public void remove(RenderSection section) {
    if (!(section.getTranslucentData() instanceof DynamicData)) return;
    boolean removed = false;
    for (var view : views.values()) {
      var entry = view.entries.remove(section);
      if (entry == null) continue;
      entry.close();
      removed = true;
    }
    if (removed) {
      geometryChanged();
      clearBatch(section);
    }
  }

  public void close(LevelRenderer renderer) {
    var view = views.remove(renderer);
    if (view == null) return;
    view.entries.forEach((section, entry) -> {
      clearBatch(section);
      entry.close();
    });
  }

  public void retarget(LevelRenderer renderer) {
    var view = views.get(renderer);
    if (view == null) return;
    for (var entry : view.entries.values()) entry.cancelPending();
    view.camera = null;
    view.pending = false;
  }

  public void exchange(LevelRenderer primary, LevelRenderer renderer, BiConsumer<E, LevelRenderer> bind) {
    if (primary == renderer) return;
    var source = views.remove(primary);
    var destination = views.remove(renderer);
    move(source, renderer, bind);
    move(destination, primary, bind);
  }

  private void move(View view, LevelRenderer renderer, BiConsumer<E, LevelRenderer> bind) {
    if (view == null) return;
    for (var entry : view.entries.values()) bind.accept(entry, renderer);
    views.put(renderer, view);
  }

  public void geometryChanged() {
    revision++;
  }

  private static void clearBatch(RenderSection section) {
    section.getRegion().clearCachedBatchFor(DefaultTerrainRenderPasses.TRANSLUCENT);
  }

  public final class View {
    private final Map<RenderSection, E> entries = new IdentityHashMap<>();
    private Vec3 camera;
    private long revision = Long.MIN_VALUE;
    private boolean pending;

    public boolean begin(Vec3 camera) {
      boolean unchanged = camera.equals(this.camera) && revision == SodiumIndexCache.this.revision && !pending;
      this.camera = camera;
      revision = SodiumIndexCache.this.revision;
      pending = false;
      return unchanged;
    }

    public E entry(RenderSection section) {
      var data = section.getTranslucentData();
      var entry = entries.get(section);
      if (entry != null && !entry.matches(data)) {
        invalidateView.accept(section.getRegion());
        entry.close();
        entries.remove(section);
        entry = null;
      }
      if (entry == null && data instanceof DynamicData dynamic) {
        entry = create.apply(dynamic);
        entry.seed(section, camera, views.values(), other -> other.entries.get(section));
        entries.put(section, entry);
      }
      return entry;
    }

    public void track(E entry) {
      pending |= entry.pending();
    }
  }
}
