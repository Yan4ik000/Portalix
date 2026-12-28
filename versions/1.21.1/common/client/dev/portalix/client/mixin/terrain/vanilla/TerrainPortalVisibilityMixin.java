package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.minecraft.VanillaSceneTerrain;
import dev.portalix.client.mixin.scene.LevelRendererAccessor;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.client.portal.terrain.PortalTerrainColumns;
import dev.portalix.client.portal.terrain.PortalTerrainViewArea;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
abstract class TerrainPortalVisibilityMixin {
  @ModifyArg(method = "setupRender", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;setCamera(Lnet/minecraft/world/phys/Vec3;)V"))
  private Vec3 portalix$sortEye(Vec3 position) {
    // Rebuild and re-sort workers read this field during the portal pass. Their indices
    // belong to the primary view. PortalTranslucentIndices supplies the other views.
    return PortalSceneManager.isPortalView() ? PortalSceneFrame.primaryState().pos : position;
  }

  @WrapOperation(method = "setupRender", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Ljava/util/List;)V"))
  private void portalix$visible(SectionOcclusionGraph graph, boolean smartCull, Camera camera,
      Frustum frustum, List<RenderSection> sections, Operation<Void> original) {
    if (((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea)
      VanillaSceneTerrain.prepare((LevelRenderer) (Object) this, smartCull, camera, frustum);
    else original.call(graph, smartCull, camera, frustum, sections);
  }

  @ModifyExpressionValue(method = "renderSectionLayer", at = @At(value = "FIELD", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;visibleSections:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
  private ObjectArrayList<RenderSection> portalix$drawn(ObjectArrayList<RenderSection> prepared) {
    if (!PortalSceneManager.isPortalView()
        || !(((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea area)) return prepared;
    var cull = PortalSceneFrame.cameraState().cullFrustum;
    var raster = PortalSceneManager.entityFrustum(cull);
    return raster == cull ? prepared : area.drawSections(prepared, raster);
  }

  @Inject(method = "applyFrustum", at = @At("HEAD"), cancellable = true)
  private void portalix$keepVisible(Frustum frustum, CallbackInfo ci) {
    if (((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea) ci.cancel();
  }

  @Inject(method = "addRecentlyCompiledSection", at = @At("HEAD"), cancellable = true)
  private void portalix$compiled(RenderSection section, CallbackInfo ci) {
    PortalSceneManager.terrainChanged(section);
    if (((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea) ci.cancel();
  }

  @Inject(method = "onChunkLoaded", at = @At("HEAD"), cancellable = true)
  private void portalix$skipUnusedGraph(ChunkPos pos, CallbackInfo ci) {
    if (((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea) ci.cancel();
  }

  @Inject(method = "isSectionCompiled", at = @At("HEAD"), cancellable = true)
  private void portalix$emptySection(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
    // Air has no RenderSection in sparse storage. Entities still render in loaded air.
    if (!(((LevelRendererAccessor) this).portalix$viewArea() instanceof PortalTerrainViewArea view)) return;
    int x = SectionPos.blockToSectionCoord(pos.getX());
    int z = SectionPos.blockToSectionCoord(pos.getZ());
    var center = view.getCameraSectionPos();
    if (Math.abs(x - center.x()) > view.getViewDistance()
        || Math.abs(z - center.z()) > view.getViewDistance()) return;
    var columns = PortalTerrainColumns.current();
    var column = columns.get(x, z);
    int index = SectionPos.blockToSectionCoord(pos.getY()) - columns.minY();
    if (column != null && index >= 0 && index < view.getLevelHeightAccessor().getSectionsCount()
        && (column[index / Long.SIZE] & (1L << (index % Long.SIZE))) == 0) ci.setReturnValue(true);
  }
}
