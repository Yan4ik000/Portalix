package dev.portalix.client.mixin.oit;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import dev.portalix.client.portal.render.OitRefractionCompiledPipeline;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FrontendRenderPipeline.class)
abstract class OitCompiledPipelineMixin implements OitRefractionCompiledPipeline {
  @Unique private OitRefractionPipeline portalix$captureVariant;

  @Override
  public void portalix$setVariant(OitRefractionPipeline variant) {
    portalix$captureVariant = variant;
  }

  @Override
  public CompiledRenderPipeline portalix$captureVariant(OitRefractionLayers layers) {
    return portalix$captureVariant.get(layers);
  }

  @Inject(method = "close", at = @At("HEAD"))
  private void portalix$closeVariant(CallbackInfo ci) {
    if (portalix$captureVariant != null) {
      portalix$captureVariant.close();
      portalix$captureVariant = null;
    }
  }
}
