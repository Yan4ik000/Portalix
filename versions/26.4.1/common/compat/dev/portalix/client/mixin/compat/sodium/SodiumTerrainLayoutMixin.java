package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.portalix.client.portal.clip.PortalClipping;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = SodiumTerrainPipelines.class, remap = false)
abstract class SodiumTerrainLayoutMixin {
  // Fractional camera compensation also needs the uniform in the primary terrain pass.
  @ModifyExpressionValue(
      method = "createShader", at = @At(value = "INVOKE", target =
          "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;withPushConstantSize(I)Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;"),
      allow = 1)
  private static RenderPipeline.Builder portalix$terrainLayout(RenderPipeline.Builder builder) {
    return builder.withBindGroupLayout(PortalClipping.LAYOUT);
  }
}
