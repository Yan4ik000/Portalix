package dev.portalix.test.client.mixin;

import dev.portalix.client.portal.terrain.PortalFrameTerrainBudget;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class RegressionSodiumTerrainBudgetMixin {
  @Unique private long portalix$submissionFrame = Long.MIN_VALUE;

  @Inject(method = "submitSectionTasks", at = @At("HEAD"))
  private void portalix$recordFrame(CallbackInfo ci) {
    portalix$submissionFrame = PortalFrameTerrainBudget.frame();
  }

  @Inject(method = "submitDeferredSectionTasks", at = @At("HEAD"), order = 900)
  private void portalix$verifyFrame(CallbackInfo ci) {
    long frame = PortalFrameTerrainBudget.frame();
    if (portalix$submissionFrame != frame)
      throw new AssertionError("Sodium deferred work used frame " + portalix$submissionFrame
          + " budget during frame " + frame);
  }
}
