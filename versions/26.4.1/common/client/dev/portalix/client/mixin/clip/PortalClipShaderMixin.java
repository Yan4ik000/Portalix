package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.util.ShaderCompileException;
import dev.portalix.client.portal.clip.PortalClipShaderInterfaces;
import dev.portalix.client.portal.clip.PortalShaderCompiler;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.ShaderDefines;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PipelineBuilder.class)
abstract class PortalClipShaderMixin {
  @Shadow @Final private GpuDevice device;
  @Unique private final PortalClipShaderInterfaces portalix$interfaces = new PortalClipShaderInterfaces();

  @WrapOperation(method = "generateBackendCreateInfo", at = @At(value = "INVOKE",
      target = "Lcom/mojang/blaze3d/pipeline/GlslCompiler;compileToSpv(Ljava/lang/String;Ljava/lang/String;Lcom/mojang/renderpearl/api/pipeline/ShaderType;Lnet/minecraft/client/renderer/ShaderDefines;Lcom/mojang/blaze3d/pipeline/ShaderSource;Lcom/mojang/renderpearl/api/device/DeviceInfo;)Ljava/nio/ByteBuffer;"),
      require = 1, allow = 1)
  private ByteBuffer portalix$clip(
      GlslCompiler compiler, String name, String source, ShaderType type, ShaderDefines defines,
      ShaderSource shaders, DeviceInfo info, Operation<ByteBuffer> original,
      @Local(argsOnly = true) RenderPipeline pipeline,
      @Share("portalixVaryingStart") LocalRef<Integer> varyingStart) throws ShaderCompileException {
    var stage = new PortalShaderCompiler(compiler, shaders, pipeline, device);
    source = portalix$interfaces.shader(stage, source, type, defines, varyingStart);
    return original.call(compiler, name, source, type, defines, shaders, info);
  }
}
