package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.TerrainPipelineVisitor;
import dev.portalix.client.compat.sodium.SodiumTerrainPipelines;
import dev.portalix.client.compat.sodium.SodiumTerrainProgram;
import dev.portalix.client.portal.clip.PortalClipPipelineCache;
import dev.portalix.client.portal.clip.PortalClipping;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
    targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer",
    remap = false)
abstract class SodiumShaderMixin implements SodiumTerrainPipelines {
  @Shadow @Final protected VertexFormat vertexFormat;

  @ModifyExpressionValue(
      method = {"createShader", "createOITShader"},
      at = @At(value = "INVOKE", target =
          "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;withPushConstantSize(I)Lcom/mojang/renderpearl/api/pipeline/RenderPipeline$Builder;"),
      require = 2, allow = 2)
  private RenderPipeline.Builder portalix$terrainLayout(RenderPipeline.Builder builder) {
    return builder.withBindGroupLayout(PortalClipping.LAYOUT);
  }

  @ModifyReturnValue(method = "compileProgram", at = @At("RETURN"))
  private RenderPipeline portalix$terrainFormat(RenderPipeline pipeline) {
    var shaders = ShaderBackend.INSTANCE;
    return shaders == null ? pipeline : shaders.terrainPipeline(pipeline, vertexFormat);
  }

  @Inject(method = "<init>", at = @At("TAIL"))
  private void portalix$preparePrograms(CallbackInfo ci) {
    PortalClipping.without(() -> portalix$visitTerrainPipelines(pipeline -> {
      RenderSystem.getCompiledPipeline(pipeline);
      RenderSystem.getCompiledPipeline(PortalClipPipelineCache.clipped(pipeline));
    }));
  }

  @Override
  public void portalix$visitTerrainPipelines(TerrainPipelineVisitor visitor) {
    var shader = (SodiumTerrainProgram) this;
    for (var pass : DefaultTerrainRenderPasses.ALL)
      visitor.accept(shader.portalix$program(pass, null));
    if (Minecraft.getInstance().options.improvedTransparency().get()) {
      for (var stage : OitStage.values())
        visitor.accept(shader.portalix$program(DefaultTerrainRenderPasses.TRANSLUCENT, stage));
    }
  }
}
