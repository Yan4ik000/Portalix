package dev.portalix.client.mixin.terrain.vanilla;

import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSection.class)
abstract class TerrainCompileQueueMixin {
  // 1.21.1 determines task priority at submission. The same distance decides whether
  // a nearby section can build without waiting for all four adjacent columns.
  @Inject(method = "getDistToPlayerSqr", at = @At("HEAD"), cancellable = true)
  private void portalix$nearestView(CallbackInfoReturnable<Double> result) {
    var cameras = PortalSceneManager.terrainWorkCameras();
    if (!cameras.isEmpty())
      result.setReturnValue(cameras.distanceSquared(((RenderSection) (Object) this).getOrigin()));
  }
}
