package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.portal.clip.PortalClipPipelineCache;
import dev.portalix.client.portal.clip.PortalClipping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
    targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer",
    remap = false)
abstract class SodiumShaderMixin {
  @Shadow @Final protected VertexFormat vertexFormat;

  @WrapOperation(
      method = "createShader",
      at = @At(value = "INVOKE", target =
          "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;build()Lcom/mojang/blaze3d/pipeline/RenderPipeline;"),
      allow = 1)
  private RenderPipeline portalix$terrainLayout(
      RenderPipeline.Builder builder, Operation<RenderPipeline> original) {
    return original.call(builder.withBindGroupLayout(PortalClipping.LAYOUT));
  }

  @ModifyReturnValue(method = "compileProgram", at = @At("RETURN"))
  private RenderPipeline portalix$terrainFormat(RenderPipeline pipeline) {
    var shaders = ShaderBackend.INSTANCE;
    return shaders == null ? pipeline : shaders.terrainPipeline(pipeline, vertexFormat);
  }

  @Inject(method = "createShader", at = @At("RETURN"))
  private void portalix$prepareProgram(CallbackInfoReturnable<RenderPipeline> cir) {
    var pipeline = cir.getReturnValue();
    var device = RenderSystem.getDevice();
    for (var program : new RenderPipeline[] {pipeline, PortalClipPipelineCache.clipped(pipeline)})
      if (!device.precompilePipeline(program).isValid())
        throw new IllegalStateException("Failed to compile portal terrain pipeline: " + program);
  }
}
