package dev.portalix.client.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.TerrainPipelineVisitor;
import dev.portalix.client.compat.sodium.SodiumTerrainPipelines;
import dev.portalix.client.portal.clip.PortalClipPipelineCache;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.render.OitRefractionLayers;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class SodiumShaderMixin implements SodiumTerrainPipelines {
  @Shadow @Final protected VertexFormat vertexFormat;
  @Shadow protected RenderPipeline activeProgram;
  @Shadow protected abstract void begin(TerrainRenderPass pass, @Nullable OitStage stage, boolean hasWaterMask);

  @ModifyExpressionValue(
      method = "begin", at = @At(value = "INVOKE", target =
          "Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/SodiumTerrainPipelines;compileProgram(Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/ShaderCompilationParameters;)Lcom/mojang/blaze3d/pipeline/RenderPipeline;"))
  private RenderPipeline portalix$terrainFormat(RenderPipeline pipeline) {
    var shaders = ShaderBackend.INSTANCE;
    return shaders == null ? pipeline : shaders.terrainPipeline(pipeline, vertexFormat);
  }

  @Inject(method = "<init>", at = @At("TAIL"))
  private void portalix$preparePrograms(CallbackInfo ci) {
    PortalClipping.without(() -> portalix$visitTerrainPipelines(key -> {
      portalix$compile(key.pipeline(), key.subpass());
      if (key.subpass().renderPassLayout() == RenderPassLayouts.OIT)
        portalix$compile(key.pipeline(), OitRefractionLayers.subpass(key.subpass()));
    }));
  }

  @Unique
  private static void portalix$compile(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
    RenderSystem.getCompiledPipeline(pipeline, subpass);
    RenderSystem.getCompiledPipeline(PortalClipPipelineCache.clipped(pipeline), subpass);
  }

  @Override
  public void portalix$visitTerrainPipelines(TerrainPipelineVisitor visitor) {
    // Let Sodium select the active fog options, vertex format and Iris overrides.
    var previous = activeProgram;
    try {
      for (var pass : DefaultTerrainRenderPasses.ALL)
        portalix$visit(pass, null, visitor);
      if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) {
        for (var stage : OitStage.values())
          portalix$visit(DefaultTerrainRenderPasses.TRANSLUCENT, stage, visitor);
      }
    } finally {
      activeProgram = previous;
    }
  }

  @Unique
  private void portalix$visit(TerrainRenderPass pass, @Nullable OitStage stage, TerrainPipelineVisitor visitor) {
    var subpass = stage == null ? RenderPassLayouts.COLOR_DEPTH.subpass(0) : stage.subpass();
    begin(pass, stage, false);
    visitor.accept(new PipelineCache.Key(activeProgram, subpass));
    if (pass.isTranslucent()) {
      begin(pass, stage, true);
      visitor.accept(new PipelineCache.Key(activeProgram, subpass));
    }
  }
}
