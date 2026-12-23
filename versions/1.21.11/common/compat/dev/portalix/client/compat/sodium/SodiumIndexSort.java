package dev.portalix.client.compat.sodium;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicData;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.TranslucentData;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public abstract class SodiumIndexSort<T extends SodiumIndexSort.Task> {
  public interface Task {
    boolean cancelled();

    CompletableFuture<SodiumIndexSortResult> result();

    Vector3fc getRelativeCameraPos();
  }

  protected final DynamicData source;
  private final SodiumSortPlanes planes;
  private final SodiumInitialSort initial;
  private final boolean nativeInitialIndices;
  private Vec3 camera;
  private Vector3fc relativeCamera;
  private CompletableFuture<SodiumIndexSortResult> pending;
  private T task;
  private SortOrder sorted;

  protected SodiumIndexSort(DynamicData source, boolean nativeInitialIndices) {
    this.source = source;
    this.nativeInitialIndices = nativeInitialIndices;
    var geometry = (SodiumSortPlanesAccess) source;
    planes = geometry.portalix$sortPlanes();
    initial = geometry.portalix$initialSort();
  }

  public final boolean matches(TranslucentData data) {
    return source == data
        && (!nativeInitialIndices || initial == ((SodiumSortPlanesAccess) source).portalix$initialSort());
  }

  public final <V> void seed(RenderSection section, Vec3 position, Iterable<V> views,
      Function<V, SodiumIndexSort<?>> find) {
    float x = (float) (position.x - section.getOriginX());
    float y = (float) (position.y - section.getOriginY());
    float z = (float) (position.z - section.getOriginZ());
    if (initial != null) {
      var initialCamera = initial.camera();
      var origin = new Vector3f(
          (float) (initialCamera.x - section.getOriginX()),
          (float) (initialCamera.y - section.getOriginY()),
          (float) (initialCamera.z - section.getOriginZ()));
      var order = new SortOrder(initialCamera, origin, initial.result());
      if (seed(order, position, x, y, z, !nativeInitialIndices)) return;
    }
    for (var view : views) {
      var previous = find.apply(view);
      if (previous != null && previous.source == source && previous.sorted != null
          && seed(previous.sorted, position, x, y, z, true)) return;
    }
  }

  private boolean seed(SortOrder order, Vec3 position, float x, float y, float z, boolean upload) {
    if (!position.equals(order.camera)
        && (!order.planeOrdered() || planes == null || planes.crossed(order.relativeCamera, x, y, z))) {
      return false;
    }
    camera = order.camera;
    relativeCamera = order.relativeCamera;
    if (upload) pending = CompletableFuture.completedFuture(order.result);
    else sorted = order;
    return true;
  }

  public final byte[] collect() {
    if (task != null && task.cancelled()) pending.cancel(false);
    if (pending == null) return null;
    if (pending.isCancelled()) {
      cancelPending();
      return null;
    }
    if (!pending.isDone()) return null;
    var result = pending.join();
    pending = null;
    task = null;
    byte[] indices = result.indices();
    boolean changed = sorted == null || !Arrays.equals(indices, sorted.result.indices());
    sorted = new SortOrder(camera, relativeCamera, result);
    return changed ? indices : null;
  }

  public final void schedule(RenderSection section, Vec3 position) {
    if (pending != null || position.equals(camera)) return;
    camera = position;
    float x = (float) (position.x - section.getOriginX());
    float y = (float) (position.y - section.getOriginY());
    float z = (float) (position.z - section.getOriginZ());
    boolean crossed = relativeCamera == null || planes == null || planes.crossed(relativeCamera, x, y, z);
    if ((sorted == null || sorted.planeOrdered()) && !crossed) return;
    var topology = sorted == null ? null : sorted.result.topology();
    task = createTask(section, new Vector3d(position.x, position.y, position.z), topology, crossed);
    relativeCamera = task.getRelativeCameraPos();
    pending = task.result();
    enqueue(task);
  }

  protected abstract T createTask(RenderSection section, Vector3d camera,
      SodiumTopoSorterAccess.State topology, boolean crossedPlane);

  protected abstract void enqueue(T task);

  public final boolean pending() {
    return pending != null;
  }

  protected final T task() {
    return task;
  }

  public final void cancelPending() {
    if (pending == null) return;
    pending.cancel(false);
    pending = null;
    task = null;
    camera = null;
    relativeCamera = null;
  }

  public final void close() {
    cancelPending();
    releaseAllocation();
  }

  protected abstract void releaseAllocation();

  private record SortOrder(Vec3 camera, Vector3fc relativeCamera, SodiumIndexSortResult result) {
    boolean planeOrdered() {
      return result.topology() == null || !result.topology().distance();
    }
  }
}
