package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.sodium.SodiumRegionBuffers;
import dev.portalix.client.compat.sodium.SodiumDynamicSections;
import dev.portalix.client.compat.sodium.SodiumPortalIndices;
import dev.portalix.client.compat.sodium.SodiumRegionDraws;
import dev.portalix.client.compat.sodium.SodiumRegionViews;
import dev.portalix.client.portal.scene.PortalSceneManager;
import java.util.Arrays;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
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
@Mixin(value = RenderRegion.class, remap = false)
abstract class SodiumRegionViewsMixin implements SodiumRegionViews, SodiumDynamicSections {
  @Shadow @Final private Map<TerrainRenderPass, MultiDrawBatch> cachedBatches;
  @Shadow @Final private Map<TerrainRenderPass, SectionRenderDataStorage> sectionRenderData;
  @Shadow private RenderRegion.DeviceResources resources;
  @Shadow private int sectionCount;
  @Unique private final SodiumRegionDraws<MultiDrawBatch> portalix$views = new SodiumRegionDraws<>(
      (RenderRegion) (Object) this, MultiDrawBatch::newBatch, MultiDrawBatch::clear, MultiDrawBatch::delete);
  @Unique private final long[] portalix$dynamic = new long[RenderRegion.REGION_SIZE / Long.SIZE];

  @Override
  public void portalix$removeGeometry(long columns) {
    var region = (RenderRegion) (Object) this;
    var sections = ((RenderRegionAccessor) region).portalix$sections();
    int count = 0;
    for (long remaining = columns; remaining != 0; remaining &= remaining - 1) {
      int first = Long.numberOfTrailingZeros(remaining) << RenderRegion.REGION_HEIGHT_SH;
      for (int y = 0; y < RenderRegion.REGION_HEIGHT; y++) if (sections[first + y] != null) count++;
    }
    if (count == 0) return;
    boolean complete = count == sectionCount;
    ((SodiumRegionBuffers) (Object) region).portalix$releaseBuffers(() -> {
      if (complete) {
        SodiumPortalIndices.remove(region);
        for (var storage : sectionRenderData.values()) storage.delete();
      } else {
        for (long remaining = columns; remaining != 0; remaining &= remaining - 1) {
          int first = Long.numberOfTrailingZeros(remaining) << RenderRegion.REGION_HEIGHT_SH;
          for (int y = 0; y < RenderRegion.REGION_HEIGHT; y++) {
            var section = sections[first + y];
            if (section == null) continue;
            SodiumPortalIndices.remove(section);
            for (var storage : sectionRenderData.values())
              storage.removeData(section.getSectionIndex());
          }
        }
      }
    });
    if (complete) {
      sectionRenderData.clear();
      if (resources != null) {
        resources.delete();
        resources = null;
      }
    }
    region.clearAllCachedBatches();
  }

  @Override
  public long[] portalix$dynamicSections() {
    return portalix$dynamic;
  }

  @Override
  public void portalix$dynamicSection(int sectionIndex, boolean dynamic) {
    int word = sectionIndex >>> 6;
    long bit = 1L << (sectionIndex & 63);
    if (dynamic) portalix$dynamic[word] |= bit;
    else portalix$dynamic[word] &= ~bit;
  }

  @ModifyReturnValue(method = "getRenderList", at = @At("RETURN"))
  private ChunkRenderList portalix$list(ChunkRenderList original) {
    return PortalSceneManager.isPortalView() ? portalix$views.list(Minecraft.getInstance().levelRenderer) : original;
  }

  @Inject(method = "getCachedBatch", at = @At("HEAD"), cancellable = true)
  private void portalix$batch(TerrainRenderPass pass, CallbackInfoReturnable<MultiDrawBatch> cir) {
    if (PortalSceneManager.isPortalView())
      cir.setReturnValue(portalix$views.batch(Minecraft.getInstance().levelRenderer, pass));
  }

  @Inject(method = "clearAllCachedBatches", at = @At("HEAD"))
  private void portalix$geometryChanged(CallbackInfo ci) {
    portalix$invalidatePortalBatches();
  }

  @Inject(method = "clearCachedBatchFor", at = @At("HEAD"))
  private void portalix$passChanged(TerrainRenderPass pass, CallbackInfo ci) {
    portalix$invalidatePortalBatches(pass);
  }

  @Override
  public void portalix$invalidatePortalBatches() {
    portalix$views.invalidateAll();
  }

  @Override
  public void portalix$invalidatePortalBatches(TerrainRenderPass pass) {
    portalix$views.invalidateAll(pass);
  }

  @Override
  public void portalix$invalidateView() {
    if (PortalSceneManager.isPortalView()) portalix$views.invalidateView(Minecraft.getInstance().levelRenderer);
    else cachedBatches.values().forEach(MultiDrawBatch::clear);
  }

  @Override
  public void portalix$invalidateView(TerrainRenderPass pass) {
    if (PortalSceneManager.isPortalView()) {
      portalix$views.invalidateView(Minecraft.getInstance().levelRenderer, pass);
    } else {
      var batch = cachedBatches.get(pass);
      if (batch != null) batch.clear();
    }
  }

  @Override
  public void portalix$releaseView(LevelRenderer renderer) {
    portalix$views.release(renderer);
  }

  @Inject(method = "delete", at = @At("HEAD"))
  private void portalix$delete(CallbackInfo ci) {
    Arrays.fill(portalix$dynamic, 0);
    portalix$views.close();
  }
}
