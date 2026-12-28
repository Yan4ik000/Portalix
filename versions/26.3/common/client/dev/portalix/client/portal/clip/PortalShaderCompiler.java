package dev.portalix.client.portal.clip;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.backend.api.SpvModule;
import com.mojang.renderpearl.frontend.shaders.GlslCompiler;
import com.mojang.renderpearl.util.ShaderCompileException;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

public record PortalShaderCompiler(GlslCompiler compiler, ShaderSource shaders, RenderPipeline pipeline) {
  SpvModule compile(Identifier id, String source, ShaderType type, ShaderDefines defines)
      throws ShaderCompileException {
    return compiler.compileToSpv(id.toString(), source, type, defines, shaders);
  }
}
