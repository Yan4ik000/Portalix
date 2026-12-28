package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.sodium.ColumnSectionMap;
import dev.portalix.client.compat.sodium.SodiumColumnRetirement;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
    targets = "net.caffeinemc.mods.sodium.client.render.chunk.storage.QueuedSectionStorage",
    remap = false)
abstract class SodiumSectionStorageMixin implements SodiumColumnRetirement {
  @Shadow @Final @Mutable private Long2ReferenceMap<RenderSection> sections;
  @Shadow @Final @Mutable private Long2ReferenceMap<RenderSection> queuedPuts;
  @Shadow @Final private LongSet queuedRemovals;
  @Shadow private boolean isQueueing;
  @Shadow private int lastPutQueueSize;
  @Shadow private int lastRemoveQueueSize;
  @Unique private boolean portalix$removingColumns;
  @Unique private final LongSet portalix$removedColumns = new LongOpenHashSet();

  @Override
  public void portalix$beginColumns() {
    portalix$removingColumns = sections instanceof ColumnSectionMap<?> && queuedPuts instanceof ColumnSectionMap<?>;
  }

  @Override
  public void portalix$endColumns() {
    portalix$removingColumns = false;
  }

  @WrapOperation(
      method = "queueRemove",
      at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongSet;add(J)Z"))
  private boolean portalix$columnRemoval(LongSet removals, long key, Operation<Boolean> original) {
    return portalix$removingColumns
        ? portalix$removedColumns.add(key & -ColumnSectionMap.HEIGHT)
        : original.call(removals, key);
  }

  @WrapOperation(
      method = "getConsistent",
      at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongSet;contains(J)Z"))
  private boolean portalix$columnAbsent(LongSet removals, long key, Operation<Boolean> original) {
    return (!portalix$removedColumns.isEmpty() && portalix$removedColumns.contains(key & -ColumnSectionMap.HEIGHT))
        || original.call(removals, key);
  }

  @Inject(method = "<init>", at = @At("TAIL"))
  private void portalix$initialCapacity(CallbackInfo ci) {
    if (!PortalSceneManager.isPortalView() && !PortalFrameTerrainBudget.hasRemoteWork()) return;
    if (sections.getClass() != Long2ReferenceOpenHashMap.class || queuedPuts.getClass() != Long2ReferenceOpenHashMap.class
        || !sections.isEmpty() || !queuedPuts.isEmpty()) return;
    sections = new ColumnSectionMap<>();
    queuedPuts = new ColumnSectionMap<>();
    var level = Minecraft.getInstance().level;
    int height = level.getMaxSectionY() - level.getMinSectionY() + 1;
    int diameter = 2 * Minecraft.getInstance().options.getEffectiveRenderDistance() + 3;
    int count =
        Math.min(ChunkTrackerHolder.get(level).getReadyChunks().size(), diameter * diameter)
            * height;
    ((ColumnSectionMap<RenderSection>) sections).ensureCapacity(count);
    ((ColumnSectionMap<RenderSection>) queuedPuts).ensureCapacity(count);
  }

  @Inject(method = "endSafeReadPhase", at = @At("HEAD"), cancellable = true)
  private void portalix$publishColumns(CallbackInfo ci) {
    if (!(sections instanceof ColumnSectionMap<?>) || !(queuedPuts instanceof ColumnSectionMap<?>)) return;
    if (isQueueing && (!portalix$removedColumns.isEmpty() || !queuedRemovals.isEmpty()
        || !queuedPuts.isEmpty())) {
      var current = (ColumnSectionMap<RenderSection>) sections;
      int removed = queuedRemovals.size();
      for (var columns = portalix$removedColumns.iterator(); columns.hasNext(); )
        removed += current.removeColumn(columns.nextLong());
      // Individual removals and pending puts are disjoint. A put can refill a removed column.
      for (var removals = queuedRemovals.iterator(); removals.hasNext(); )
        current.remove(removals.nextLong());
      lastPutQueueSize = queuedPuts.size();
      lastRemoveQueueSize = removed;
      if (lastPutQueueSize != 0) current.moveFrom((ColumnSectionMap<RenderSection>) queuedPuts);
      queuedRemovals.clear();
      portalix$removedColumns.clear();
    }
    isQueueing = false;
    ci.cancel();
  }

  @Inject(method = "deleteAll", at = @At("RETURN"))
  private void portalix$clearColumns(CallbackInfo ci) {
    portalix$removedColumns.clear();
  }
}
