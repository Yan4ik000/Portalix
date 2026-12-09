package dev.portalix.client.mixin.terrain.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.PortalTerrainBackend;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class TerrainMeshPublicationMixin {
  @WrapOperation(method = "setSectionMesh", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/LevelRenderer;addRecentlyCompiledSection(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;)V"))
  private void portalix$notifyViews(LevelRenderer renderer, SectionRenderDispatcher.RenderSection section,
      Operation<Void> original) {
    if (PortalTerrainBackend.usesVanillaChunkEvents()) PortalSceneManager.terrainChanged(section);
    else original.call(renderer, section);
  }
}
