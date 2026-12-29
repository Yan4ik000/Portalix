package dev.portalix.client.mixin.oit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.client.portal.render.OitRefractionPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FrontendRenderPass.class)
abstract class OitRenderPassMixin implements OitRefractionPass {
  @Unique private OitRefractionLayers portalix$refractionLayers;

  @Override
  public void portalix$capture(OitRefractionLayers layers) {
    portalix$refractionLayers = layers;
  }

  @Inject(method = "nextSubpass", at = @At("RETURN"))
  private void portalix$bindWaveDepth(CallbackInfo ci) {
    if (portalix$refractionLayers == null) return;
    var pass = (RenderPass) (Object) this;
    if (OitRefractionLayers.captures(pass.activeSubpass()))
      pass.setUniform("PortalWaveDepth", portalix$refractionLayers.waveDepth(),
          RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
  }

  @Inject(method = "setPipeline", at = @At("HEAD"))
  private void portalix$checkCapture(CompiledRenderPipeline pipeline, CallbackInfo ci) {
    if (portalix$refractionLayers == null) return;
    if (pipeline instanceof FrontendRenderPipeline compiled
        && OitRefractionLayers.captures(compiled.subpass())
        && !compiled.uniformIndices().containsKey("PortalWaveDepth"))
      portalix$refractionLayers.markIncomplete();
  }
}
