package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.textures.GpuSampler;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.compat.sodium.SodiumPortalFrustum;
import dev.portalix.client.compat.sodium.v08.SharedSodiumTerrain;
import dev.portalix.client.compat.sodium.v08.SodiumPortalIndices;
import dev.portalix.client.compat.sodium.v08.SodiumRegionViews;
import dev.portalix.client.compat.sodium.v08.SodiumSceneView;
import dev.portalix.client.compat.sodium.v08.SodiumViewCamera;
import dev.portalix.client.compat.sodium.v08.SodiumViewSortTask;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import dev.portalix.compat.java.ScopedValue;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.PriorityQueue;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.JobDurationEstimator;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.MeshTaskSizeEstimator;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.UploadDurationEstimator;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.estimation.UploadResourceBudget;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.OcclusionSectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SectionCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.SortedRenderLists;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.SortBehavior;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class SodiumSharedTerrainMixin implements SharedSodiumTerrain {
  @Shadow @Final private Long2ReferenceMap<RenderSection> sectionByPosition;
  @Shadow @Final private RenderRegionManager regions;
  @Shadow @Final private ChunkBuilder builder;
  @Shadow @Final private int renderDistance;
  @Shadow @Final private SortBehavior sortBehavior;
  @Shadow @Final private JobDurationEstimator jobDurationEstimator;
  @Shadow @Final private MeshTaskSizeEstimator meshTaskSizeEstimator;
  @Shadow @Final private UploadDurationEstimator jobUploadDurationEstimator;
  @Shadow private SortedRenderLists renderLists;
  @Shadow private SectionCollector sectionCollector;
  @Shadow private SectionCollector lastSectionCollector;
  @Shadow private Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists;
  @Shadow private Vector3dc cameraPosition;
  @Shadow private int lastUpdatedFrame;
  @Shadow private boolean needsGraphUpdate;

  @Unique private final Map<LevelRenderer, SodiumSceneView> portalix$views = new IdentityHashMap<>();
  @Unique private final PriorityQueue<SodiumViewSortTask> portalix$sorts = new PriorityQueue<>();
  @Unique private SodiumSceneView.CullingFootprint portalix$primaryCulling;
  @Unique private boolean portalix$primaryCanOcclude;
  @Unique private SodiumSceneView portalix$incomingView;
  @Unique private long portalix$revision;
  @Unique private int portalix$shadowFrame;

  @Shadow
  private boolean createTerrainRenderList(Camera camera, Viewport viewport, FogParameters fog,
      int frame, boolean spectator) {
    throw new AssertionError();
  }

  @Shadow
  private boolean shouldUseOcclusionCulling(Camera camera, boolean spectator) {
    throw new AssertionError();
  }

  @Shadow
  private float getSearchDistance(FogParameters fog) {
    throw new AssertionError();
  }

  @Shadow
  private void resetRenderLists() {
    throw new AssertionError();
  }

  @Shadow
  public abstract void tickVisibleRenders();

  @Inject(method = "prepareFrame", at = @At("HEAD"), cancellable = true)
  private void portalix$ignoreShadowFrameTiming(Vector3dc cameraPosition, CallbackInfo callback) {
    if (IrisShaders.shadowPass()) callback.cancel();
  }

  @Override
  public void portalix$prepareShadow(Runnable prepare) {
    // Iris separates the render lists, but Sodium also uses the collector and its frame for world visibility.
    int primaryFrame = lastUpdatedFrame;
    boolean primaryDirty = needsGraphUpdate;
    var primaryCollector = sectionCollector;
    var primaryLastCollector = lastSectionCollector;
    lastUpdatedFrame = portalix$shadowFrame;
    sectionCollector = null;
    lastSectionCollector = null;
    try {
      prepare.run();
    } finally {
      portalix$shadowFrame = lastUpdatedFrame;
      lastUpdatedFrame = primaryFrame;
      needsGraphUpdate = primaryDirty;
      sectionCollector = primaryCollector;
      lastSectionCollector = primaryLastCollector;
    }
  }

  @ModifyReturnValue(method = "getSearchDistance", at = @At("RETURN"))
  private float portalix$viewDistance(float original, FogParameters fog) {
    return SodiumSceneView.culling() == null ? original : portalix$searchDistance(fog);
  }

  @Unique
  private static float portalix$searchDistance(FogParameters fog) {
    float distance = PortalSceneManager.terrainRadius() * 16.0f;
    return SodiumClientMod.options().performance.useFogOcclusion && Mth.equal(fog.alpha(), 1.0f)
        ? Math.min(distance, fog.cullDistance() + 0.5f) : distance;
  }

  @Override
  public void portalix$prepareView(LevelRenderer renderer, Camera camera, Viewport viewport,
      FogParameters fog, boolean spectator) {
    var state = SodiumViewCamera.portal();
    var view = portalix$views.computeIfAbsent(renderer, SodiumSceneView::new);
    view.usedFrame = PortalFrameTerrainBudget.frame();
    float distance = portalix$searchDistance(fog);
    boolean occlusionCulling = shouldUseOcclusionCulling(camera, spectator);
    if (view.needsRevisitForPendingUpdates()
        || !view.matches(state, viewport, distance, spectator, occlusionCulling, portalix$revision)) {
      int frame = view.update(state, viewport, distance, spectator, occlusionCulling, portalix$revision);
      var previousLists = renderLists;
      var previousCollector = sectionCollector;
      var previousLastCollector = lastSectionCollector;
      var previousTasks = taskLists;
      try {
        taskLists = Map.of();
        ScopedValue.where(SodiumSceneView.ACTIVE, view).run(() -> {
          view.cull(() -> createTerrainRenderList(camera, viewport, fog, frame, spectator));
          view.prepareLists(sectionCollector, SodiumPortalFrustum.drawViewport(viewport));
        });
      } finally {
        renderLists = previousLists;
        sectionCollector = previousCollector;
        lastSectionCollector = previousLastCollector;
        taskLists = previousTasks;
      }
    } else {
      ScopedValue.where(SodiumSceneView.ACTIVE, view).run(() ->
          view.prepareLists(view.collector, SodiumPortalFrustum.drawViewport(viewport)));
    }
    var previousLists = renderLists;
    try {
      renderLists = view.lists;
      tickVisibleRenders();
    } finally {
      renderLists = previousLists;
    }
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    if (portalix$views.remove(renderer) == portalix$incomingView) portalix$incomingView = null;
    for (var region : regions.getLoadedRegions()) ((SodiumRegionViews) region).portalix$releaseView(renderer);
  }

  @Override
  public void portalix$exchangePrimary(LevelRenderer renderer) {
    portalix$incomingView = portalix$views.get(renderer);
    portalix$primaryCulling = null;
    needsGraphUpdate = true;
  }

  @WrapOperation(method = "update", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;createTerrainRenderList(Lnet/minecraft/client/Camera;Lnet/caffeinemc/mods/sodium/client/render/viewport/Viewport;Lnet/caffeinemc/mods/sodium/client/util/FogParameters;IZ)Z"))
  private boolean portalix$adoptPreparedView(RenderSectionManager manager, Camera camera, Viewport viewport,
      FogParameters fog, int frame, boolean spectator, Operation<Boolean> original) {
    if (PortalSceneManager.isPortalView() || IrisShaders.shadowPass())
      return original.call(manager, camera, viewport, fog, frame, spectator);
    boolean occlusionCulling = shouldUseOcclusionCulling(camera, spectator);
    var prepared = portalix$incomingView;
    var state = SodiumViewCamera.current();
    if (prepared == null || state == null || !prepared.matches(state, viewport, getSearchDistance(fog), spectator,
        occlusionCulling, portalix$revision)) {
      boolean revisit = original.call(manager, camera, viewport, fog, frame, spectator);
      portalix$primaryCanOcclude = occlusionCulling && sectionCollector instanceof OcclusionSectionCollector;
      return revisit;
    }

    // The graph result is reusable, but its lists belong to the portal's region caches.
    portalix$primaryCanOcclude = occlusionCulling && prepared.collector instanceof OcclusionSectionCollector;
    resetRenderLists();
    var rebuildQueue = SodiumClientMod.options().performance.chunkBuildDeferMode.getImportantRebuildQueueType();
    var sortQueue = sortBehavior.getDeferMode().getImportantRebuildQueueType();
    var primary = new OcclusionSectionCollector(frame, rebuildQueue, sortQueue);
    prepared.populatePrimary(primary, frame);
    sectionCollector = primary;
    lastSectionCollector = null;
    taskLists = primary.getTaskLists();
    return primary.needsRevisitForPendingUpdates();
  }

  @Override
  public void portalix$invalidateViews() {
    portalix$revision++;
    SodiumPortalIndices.geometryChanged();
    PortalTerrainBackend.invalidatePrimaryDemand();
  }

  @Override
  public void portalix$queueSort(SodiumViewSortTask task) {
    task.prioritize(renderDistance * 16.0f);
    portalix$sorts.add(task);
  }

  @WrapOperation(method = "updateChunks", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;submitSectionTasks(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJobCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/estimation/UploadResourceBudget;)V"))
  private void portalix$submitViewSorts(RenderSectionManager manager, ChunkJobCollector immediate,
      ChunkJobCollector semiImportant, ChunkJobCollector deferred, UploadResourceBudget budget,
      Operation<Void> original) {
    original.call(manager, immediate, semiImportant, deferred, budget);
    while (!portalix$sorts.isEmpty() && deferred.hasBudgetRemaining() && budget.isAvailable()) {
      var task = portalix$sorts.remove();
      if (task.cancelled()) continue;
      if (task.section().isDisposed() || !PortalSceneManager.isActiveView(task.view)) {
        task.result().cancel(false);
        continue;
      }
      task.calculateEstimations(jobDurationEstimator, meshTaskSizeEstimator, jobUploadDurationEstimator);
      task.job = builder.scheduleTask(task, false, deferred::onJobFinished, false);
      deferred.addSubmittedJob(task.job);
      budget.consume(task.getEstimatedUploadDuration(), task.getEstimatedSize());
    }
  }

  @ModifyReturnValue(method = "collectChunkBuildResults", at = @At("RETURN"))
  private ArrayList<BuilderTaskOutput> portalix$completedViewSorts(ArrayList<BuilderTaskOutput> outputs) {
    outputs.removeIf(output -> {
      if (!(output instanceof SodiumViewSortTask.Output sorted)) return false;
      sorted.publish();
      return true;
    });
    return outputs;
  }

  @Inject(method = "destroy", at = @At("HEAD"))
  private void portalix$cancelViewWork(CallbackInfo callback) {
    portalix$sorts.forEach(task -> task.result().cancel(false));
    portalix$sorts.clear();
    portalix$views.keySet().forEach(SodiumPortalIndices::close);
    portalix$views.clear();
  }

  @Inject(method = "updateSectionInfo", at = @At("RETURN"))
  private void portalix$sectionChanged(RenderSection section, BuiltSectionInfo info,
      CallbackInfoReturnable<Boolean> callback) {
    if (callback.getReturnValue()) portalix$invalidateViews();
  }

  @Inject(method = {"onSectionAdded", "onSectionRemoved"}, at = @At("RETURN"))
  private void portalix$sectionsChanged(CallbackInfo callback) {
    portalix$invalidateViews();
  }

  @Inject(method = "scheduleRebuild", at = @At("RETURN"))
  private void portalix$scheduled(CallbackInfo callback) {
    portalix$invalidateViews();
  }

  @Inject(method = "update", at = @At("RETURN"))
  private void portalix$snapshotPrimaryVisibility(CallbackInfo callback) {
    if (PortalSceneManager.isPortalView() || IrisShaders.shadowPass()) return;
    var camera = SodiumViewCamera.current();
    portalix$primaryCulling = camera == null || camera.frustum() == null
        ? null : SodiumSceneView.CullingFootprint.capture(camera);
  }

  @Unique
  private SodiumSceneView portalix$currentView() {
    return PortalSceneManager.isPortalView() && !IrisShaders.shadowPass()
        ? portalix$views.get(Minecraft.getInstance().levelRenderer) : null;
  }

  @Inject(method = "getRenderLists", at = @At("HEAD"), cancellable = true)
  private void portalix$activeLists(CallbackInfoReturnable<SortedRenderLists> callback) {
    var view = portalix$currentView();
    if (view != null) callback.setReturnValue(view.lists);
  }

  @WrapMethod(method = "renderLayer")
  private void portalix$renderView(ChunkRenderMatrices matrices, TerrainRenderPass pass,
      double x, double y, double z, FogParameters fog, GpuSampler sampler, Operation<Void> original) {
    var view = portalix$currentView();
    if (view == null) {
      original.call(matrices, pass, x, y, z, fog, sampler);
      return;
    }
    var previous = renderLists;
    try {
      renderLists = view.lists;
      ScopedValue.where(SodiumSceneView.ACTIVE, view).run(() ->
          original.call(matrices, pass, x, y, z, fog, sampler));
    } finally {
      renderLists = previous;
    }
  }

  @Inject(method = "isSectionVisible", at = @At("HEAD"), cancellable = true)
  private void portalix$activeVisibility(int x, int y, int z, CallbackInfoReturnable<Boolean> callback) {
    var view = portalix$currentView();
    if (view != null) callback.setReturnValue(view.shows(sectionByPosition.get(SectionPos.asLong(x, y, z))));
  }

  @WrapMethod(method = "updateChunks")
  private void portalix$shareMeshWork(boolean immediate, Operation<Void> original) {
    if (cameraPosition == null || IrisShaders.shadowPass()) {
      original.call(immediate);
      return;
    }
    long frame = PortalFrameTerrainBudget.frame();
    ArrayList<SodiumSceneView> active = null;
    for (var view : portalix$views.values()) {
      if (view.collector != null && (view == portalix$incomingView
          || view.usedFrame >= frame - 1 && PortalSceneManager.isActiveView(view.renderer))) {
        if (active == null) active = new ArrayList<>();
        active.add(view);
      }
    }
    // The incoming camera may require a new graph, but its portal already found useful mesh work.
    portalix$incomingView = null;
    if (active == null) {
      original.call(immediate);
      return;
    }
    var primary = taskLists;
    EnumMap<TaskQueueType, ArrayDeque<RenderSection>> merged = null;
    var eye = cameraPosition;
    for (var type : TaskQueueType.values()) {
      IdentityHashMap<RenderSection, Float> sections = null;
      for (var view : active) {
        var position = view.position();
        for (var section : view.collector.getTaskLists().get(type)) {
          int update = section.getPendingUpdate();
          if (section.isDisposed() || section.getRunningJob() != null
              || !ChunkUpdateTypes.isInitialBuild(update) && !ChunkUpdateTypes.isRebuild(update)) continue;
          if (sections == null) {
            sections = new IdentityHashMap<>();
            for (var main : primary.get(type)) {
              if (!portalix$finishedWork(main))
                sections.put(main, main.getSquaredDistance((float) eye.x(), (float) eye.y(), (float) eye.z()));
            }
          }
          float distance = section.getSquaredDistance((float) position.x, (float) position.y, (float) position.z);
          sections.merge(section, distance, Math::min);
        }
      }
      if (sections == null) continue;
      if (merged == null) {
        merged = new EnumMap<>(TaskQueueType.class);
        merged.putAll(primary);
      }
      var queue = new ArrayDeque<RenderSection>();
      sections.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(type.queueSizeLimit())
          .forEach(entry -> queue.add(entry.getKey()));
      merged.put(type, queue);
    }
    if (merged == null) {
      original.call(immediate);
      return;
    }
    try {
      taskLists = merged;
      original.call(immediate);
    } finally {
      taskLists = primary;
      for (var entry : merged.entrySet()) {
        var queue = primary.get(entry.getKey());
        if (queue != entry.getValue()) queue.removeIf(SodiumSharedTerrainMixin::portalix$finishedWork);
      }
    }
  }

  @Unique
  private static boolean portalix$finishedWork(RenderSection section) {
    return section.isDisposed() || section.getPendingUpdate() == 0;
  }

  @Override
  public boolean portalix$primaryOccluderReady(SodiumViewCamera camera, BlockPos wall) {
    if (needsGraphUpdate || !portalix$atCamera(camera)) return false;
    // The collector can leave distant sections pending even after the wall was uploaded.
    var section = sectionByPosition.get(SectionPos.asLong(wall));
    return section != null && section.getLastVisibleFrame() == lastUpdatedFrame && SodiumSceneView.meshReady(section);
  }

  @Override
  public boolean portalix$meshesReady(LevelRenderer renderer, SodiumViewCamera camera) {
    var view = portalix$views.get(renderer);
    if (view != null) return view.matches(camera, portalix$revision) && view.meshesReady();
    if (PortalSceneManager.isPortalView() || needsGraphUpdate || !portalix$atCamera(camera)) return false;
    for (var section : sectionByPosition.values()) {
      if (section.getLastVisibleFrame() == lastUpdatedFrame && !SodiumSceneView.meshReady(section)) return false;
    }
    return true;
  }

  @Override
  public boolean portalix$occludes(SodiumViewCamera camera, AABB bounds) {
    if (!portalix$primaryCanOcclude || needsGraphUpdate || !portalix$atCamera(camera)
        || !camera.frustum().isVisible(bounds)) return false;
    int x0 = SectionPos.posToSectionCoord(bounds.minX), x1 = SectionPos.posToSectionCoord(bounds.maxX);
    int y0 = SectionPos.posToSectionCoord(bounds.minY), y1 = SectionPos.posToSectionCoord(bounds.maxY);
    int z0 = SectionPos.posToSectionCoord(bounds.minZ), z1 = SectionPos.posToSectionCoord(bounds.maxZ);
    for (int x = x0; x <= x1; x++)
      for (int y = y0; y <= y1; y++)
        for (int z = z0; z <= z1; z++) {
          var section = sectionByPosition.get(SectionPos.asLong(x, y, z));
          if (section == null || !section.isBuilt() || section.getLastVisibleFrame() == lastUpdatedFrame) return false;
        }
    return true;
  }

  @Unique
  private boolean portalix$atCamera(SodiumViewCamera camera) {
    return cameraPosition != null && cameraPosition.equals(camera.position().x, camera.position().y, camera.position().z)
        && portalix$primaryCulling != null && portalix$primaryCulling.matches(camera);
  }
}
