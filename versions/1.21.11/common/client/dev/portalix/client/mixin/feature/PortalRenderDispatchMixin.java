package dev.portalix.client.mixin.feature;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.platform.ClientPlatform.Phase;
import dev.portalix.client.render.PortalRenderQueue;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FeatureRenderDispatcher.class)
abstract class PortalRenderDispatchMixin {
  @Shadow @Final private SubmitNodeStorage submitNodeStorage;
  @Shadow @Final private MultiBufferSource.BufferSource bufferSource;

  @Inject(method = "renderAllFeatures", at = @At("HEAD"))
  private void portalix$drawTerrainMarkers(CallbackInfo ci) {
    PortalRenderQueue.drawPhase(submitNodeStorage, bufferSource, Phase.BEFORE_ENTITIES);
  }

  @WrapOperation(method = "renderAllFeatures", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/feature/CustomFeatureRenderer;render(Lnet/minecraft/client/renderer/SubmitNodeCollection;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V"))
  private void portalix$drawSolidsBeforeEffects(CustomFeatureRenderer renderer, SubmitNodeCollection nodes,
      MultiBufferSource.BufferSource buffers, Operation<Void> render) {
    var queue = PortalRenderQueue.of(nodes);
    if (queue.hasSubmissions(Phase.SOLID)) {
      buffers.endBatch();
      queue.draw(Phase.SOLID);
    }
    render.call(renderer, nodes, buffers);
  }

  @Inject(method = "renderAllFeatures", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/SubmitNodeStorage;clear()V"))
  private void portalix$drawModFeatures(CallbackInfo ci) {
    PortalRenderQueue.drawPhase(submitNodeStorage, bufferSource, Phase.TRANSLUCENT_CUSTOM_GEOMETRY);
  }
}
