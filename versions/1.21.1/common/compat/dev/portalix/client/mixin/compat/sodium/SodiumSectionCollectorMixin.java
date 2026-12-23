package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.sodium.SodiumTerrainIntegration;
import dev.portalix.client.compat.sodium.SodiumVisibility;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {
    "net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector",
    "net.caffeinemc.mods.sodium.client.render.chunk.lists.SectionCollector"
}, remap = false)
abstract class SodiumSectionCollectorMixin implements SodiumVisibility.Collector {
  @Shadow(remap = false) @Final private int frame;

  @Inject(method = "visit(Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;)V", at = @At("HEAD"))
  private void portalix$visible(RenderSection section, CallbackInfo callback) {
    // Tree traversal skips the stamp that the occlusion culler writes for entity visibility.
    if (section.getLastVisibleFrame() != frame) section.setLastVisibleFrame(frame);
    SodiumTerrainIntegration.visit(section);
  }

  // Both collectors check for a running job only when an update is queued. A built
  // section can still be waiting for budget, before its submission frame changes.
  @Group(name = "portalix$pending", min = 1, max = 1)
  @Inject(method = "addToRebuildLists", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;getTaskCancellationToken()Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;"),
      require = 0)
  private void portalix$legacyPending(CallbackInfo ci) {
    SodiumTerrainIntegration.pendingUpdate();
  }

  @Group(name = "portalix$pending", min = 1, max = 1)
  @Inject(method = "visit(Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;I)V",
      at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;getRunningJob()Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/executor/ChunkJob;"),
      require = 0)
  private void portalix$pending(CallbackInfo ci) {
    SodiumTerrainIntegration.pendingUpdate();
  }
}
