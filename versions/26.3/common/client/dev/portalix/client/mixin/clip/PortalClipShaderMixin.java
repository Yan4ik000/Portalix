package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.backend.api.SpvModule;
import com.mojang.renderpearl.frontend.shaders.GlslCompiler;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;
import com.mojang.renderpearl.util.ShaderCompileException;
import dev.portalix.client.portal.clip.PortalClipShaderInterfaces;
import dev.portalix.client.portal.clip.PortalShaderCompiler;
import net.minecraft.client.renderer.ShaderDefines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PipelineBuilder.class)
abstract class PortalClipShaderMixin {
  @Unique private final PortalClipShaderInterfaces portalix$interfaces = new PortalClipShaderInterfaces();

  @WrapOperation(method = "generateBackendCreateInfo", at = @At(value = "INVOKE",
      target = "Lcom/mojang/renderpearl/frontend/shaders/GlslCompiler;compileToSpv(Ljava/lang/String;Ljava/lang/String;Lcom/mojang/renderpearl/api/pipeline/ShaderType;Lnet/minecraft/client/renderer/ShaderDefines;Lcom/mojang/renderpearl/api/pipeline/ShaderSource;)Lcom/mojang/renderpearl/backend/api/SpvModule;"),
      require = 1, allow = 1)
  private SpvModule portalix$clip(
      GlslCompiler compiler, String name, String source, ShaderType type, ShaderDefines defines,
      ShaderSource shaders, Operation<SpvModule> original, @Local(argsOnly = true) RenderPipeline pipeline,
      @Share("portalixVaryingStart") LocalRef<Integer> varyingStart) throws ShaderCompileException {
    var stage = new PortalShaderCompiler(compiler, shaders, pipeline);
    source = portalix$interfaces.shader(stage, source, type, defines, varyingStart);
    return original.call(compiler, name, source, type, defines, shaders);
  }
}
