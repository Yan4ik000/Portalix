package dev.portalix.client.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.portalix.client.compat.minecraft.MinecraftPortalChunks;
import dev.portalix.client.world.SectionLightUpdates;
import dev.portalix.portal.PortalTopology;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class PortalLightUpdatesMixin {
  @Shadow @Final private LevelExtractor levelExtractor;
  @Unique private @Nullable SectionLightUpdates portalix$lightUpdates;

  @WrapMethod(method = "pollLightUpdates")
  private void portalix$lightBatch(Operation<Void> original) {
    var level = (ClientLevel) (Object) this;
    if (portalix$lightUpdates != null || PortalTopology.links(level).isEmpty()) {
      original.call();
      return;
    }
    var chunks = ((MinecraftPortalChunks.Access) level.getChunkSource()).portalix$chunks();
    var updates = chunks.remoteLightUpdates();
    portalix$lightUpdates = updates;
    try {
      original.call();
    } finally {
      portalix$lightUpdates = null;
      if (updates != null) updates.drain(levelExtractor::setSectionDirty);
    }
  }

  @WrapWithCondition(method = "setSectionRangeDirty", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;setSectionRangeDirty(IIIIII)V"))
  private boolean portalix$mergeLightColumns(
      LevelExtractor renderer, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    return portalix$lightUpdates == null
        || !portalix$lightUpdates.collect(minX, minY, minZ, maxX, maxY, maxZ);
  }

  @WrapWithCondition(method = "setSectionDirtyWithNeighbors", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;setSectionDirtyWithNeighbors(III)V"))
  private boolean portalix$mergeLightNeighbors(LevelExtractor renderer, int x, int y, int z) {
    return portalix$lightUpdates == null
        || !portalix$lightUpdates.collect(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
  }

  // Keep the regular per-frame budget when a remote view pushes the queue past the drain threshold.
  @ModifyExpressionValue(method = "pollLightUpdates", at = @At(value = "CONSTANT", args = "intValue=1000"))
  private int portalix$drainThreshold(int threshold) {
    return portalix$lightUpdates == null ? threshold : Integer.MAX_VALUE;
  }
}
