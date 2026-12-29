package dev.portalix.client.mixin.terrain.vanilla;

import dev.portalix.client.portal.terrain.SectionTaskCancellation;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection.SectionTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionTask.class)
abstract class TerrainCancellationMixin implements SectionTaskCancellation {
  @Shadow protected volatile boolean isCancelled;
  @Unique private volatile AtomicBoolean portalix$meshCancellation;

  @Override
  public boolean portalix$cancelled() {
    return isCancelled;
  }

  @Override
  public AtomicBoolean portalix$meshCancellation() {
    // A published mesh must not retain the compile task and its entire render region.
    // Publish the token before checking for cancellation racing with mesh creation.
    var token = new AtomicBoolean();
    portalix$meshCancellation = token;
    if (isCancelled) token.set(true);
    return token;
  }

  @Inject(method = "cancel", at = @At("RETURN"))
  private void portalix$cancelMesh(CallbackInfo ci) {
    var token = portalix$meshCancellation;
    if (token != null && isCancelled) token.set(true);
  }
}
