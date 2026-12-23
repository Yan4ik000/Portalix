package dev.portalix.client.mixin.terrain.vanilla;

import dev.portalix.client.portal.terrain.TerrainRebuildStatus;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.SectionTaskResult;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection.RebuildTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RebuildTask.class)
abstract class TerrainRebuildMixin implements TerrainRebuildStatus {
  @Unique private volatile CompletableFuture<SectionTaskResult> portalix$publication;

  @Inject(method = "doTask", at = @At("RETURN"))
  private void portalix$publication(CallbackInfoReturnable<CompletableFuture<SectionTaskResult>> result) {
    // The returned stage covers the uploads AND setCompiled, including an empty section.
    portalix$publication = result.getReturnValue();
  }

  @Override
  public boolean portalix$published() {
    var future = portalix$publication;
    return future != null && future.state() == Future.State.SUCCESS
        && future.resultNow() == SectionTaskResult.SUCCESSFUL;
  }
}
