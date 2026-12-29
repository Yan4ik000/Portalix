package dev.portalix.client.portal.clip;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.SpvModule;
import com.mojang.renderpearl.util.ShaderCompileException;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

public record PortalShaderCompiler(
    GlslCompiler compiler, ShaderSource shaders, RenderPipeline pipeline, GpuDevice device) {
  SpvModule compile(Identifier id, String source, ShaderType type, ShaderDefines defines)
      throws ShaderCompileException {
    var bytes = compiler.compileToSpv(id.toString(), source, type, defines, shaders, device.getDeviceInfo());
    return device.createSpvModule(id.toString(), bytes, type, "main");
  }
}
