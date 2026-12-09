package dev.portalix.client.mixin.oit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import dev.portalix.client.portal.render.OitRefractionCompiledPipeline;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(FrontendRenderPass.class)
abstract class OitRenderPassMixin implements OitRefractionPass {
  @Unique private OitRefractionLayers portalix$refractionLayers;

  @Override
  public void portalix$capture(OitRefractionLayers layers) {
    portalix$refractionLayers = layers;
  }

  @WrapMethod(method = "setPipeline")
  private void portalix$bindCapturePipeline(CompiledRenderPipeline pipeline, Operation<Void> original) {
    if (portalix$refractionLayers != null) {
      pipeline = ((OitRefractionCompiledPipeline) pipeline).portalix$captureVariant(portalix$refractionLayers);
    }
    original.call(pipeline);
  }
}
