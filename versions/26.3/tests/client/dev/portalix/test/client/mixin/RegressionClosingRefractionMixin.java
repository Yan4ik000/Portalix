package dev.portalix.test.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.portalix.client.portal.render.OitRefractionLayers;
import dev.portalix.test.client.ClientAssertions;
import dev.portalix.test.client.ClosingRefractionProbe;
import dev.portalix.test.client.OitLayerOrderProbe;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "dev.portalix.client.portal.render.OitPortalRefraction", remap = false)
abstract class RegressionClosingRefractionMixin {
  @Shadow @Final private static RenderPipeline WAVE_DEPTH;
  @Shadow @Final private static RenderPipeline LAYERED_WAVE;
  @Shadow @Final private RenderTarget target;
  @Shadow abstract OitRefractionLayers layers();

  @WrapMethod(method = "draw(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/List;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V")
  private void portalix$observeRefraction(
      GpuTextureView depthBounds, List<GpuTextureView> transmittance, GpuTextureView accumulated,
      Operation<Void> original) {
    ClosingRefractionProbe.draw(target, () -> original.call(depthBounds, transmittance, accumulated), () -> {
      var layers = layers();
      ClientAssertions.check(layers != null && layers.complete(),
          "The world did not provide a complete pre-composite capture for portal refraction");
      return OitLayerOrderProbe.verify(WAVE_DEPTH, LAYERED_WAVE, transmittance.size());
    });
  }
}
