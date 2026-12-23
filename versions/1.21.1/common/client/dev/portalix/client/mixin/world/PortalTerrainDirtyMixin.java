package dev.portalix.client.mixin.world;

import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class PortalTerrainDirtyMixin {
  @Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
  private void portalix$invalidateLightAndBlocks(int x, int y, int z, boolean playerChanged, CallbackInfo ci) {
    var level = net.minecraft.client.Minecraft.getInstance().level;
    if (level != null && !level.isOutsideBuildHeight(y * 16)) {
      var chunks = level.getChunkSource();
      var chunk = chunks.getChunk(x, z, false);
      if (chunk != null) {
        ((dev.portalix.client.compat.minecraft.MinecraftPortalChunks.Access) chunks).portalix$chunks()
            .sectionChanged(x, y, z, chunk.getSection(level.getSectionIndexFromSectionY(y)).hasOnlyAir());
      }
    }
    PortalSceneManager.invalidateTerrainPreparation(x, y, z);
  }
}
