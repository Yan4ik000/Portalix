package dev.portalix.client.mixin.compat.sodium.v08;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import dev.portalix.client.portal.clip.PortalClipping;
import java.util.Map;
import java.util.WeakHashMap;
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.gl.shader.GlShader;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderConstants;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderParser;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderType;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.minecraft.resources.Identifier;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class SodiumShaderMixin {
  @Shadow protected GlProgram<ChunkShaderInterface> activeProgram;

  @Unique private static final int PORTALIX_CLIP_BINDING = 1;
  @Unique private final Map<GlProgram<?>, Integer> portalix$separateOcclusion = new WeakHashMap<>();

  @WrapOperation(
      method = "createShader",
      at = @At(value = "INVOKE", desc = @Desc(owner = ShaderLoader.class, value = "loadShader",
          args = {ShaderType.class, Identifier.class, ShaderConstants.class},
          ret = GlShader.class)),
      require = 2,
      allow = 2)
  private GlShader portalix$clipShader(ShaderType type,
      Identifier name, ShaderConstants constants, Operation<GlShader> original) {
    var parsed = ShaderParser.parseShader(ShaderLoader.getShaderSource(name), constants);
    var source = SodiumShaderAbi.clipLegacy(name, parsed.src(), type == ShaderType.VERTEX);
    return new GlShader(type, name, new ShaderParser.ParsedShader(source, parsed.includeIds()));
  }

  @Inject(method = "begin", at = @At("TAIL"))
  private void portalix$bindClip(CallbackInfo ci) {
    int separateOcclusion = portalix$separateOcclusion.computeIfAbsent(activeProgram, program -> {
      if (program.bindUniformBlockOptional(PortalClipping.UNIFORM_NAME, PORTALIX_CLIP_BINDING) == null)
        program.bindUniformBlock("iris_" + PortalClipping.UNIFORM_NAME, PORTALIX_CLIP_BINDING);
      return GL20C.glGetUniformLocation(program.handle(), SodiumShaderAbi.SEPARATE_OCCLUSION);
    });
    var clip = PortalClipping.uniform();
    GL31C.glBindBufferRange(GL31C.GL_UNIFORM_BUFFER, PORTALIX_CLIP_BINDING,
        ((GlBufferAccessor) clip.buffer()).portalix$handle(), clip.offset(), clip.length());
    if (separateOcclusion >= 0) {
      var shaders = ShaderBackend.INSTANCE;
      GL20C.glUniform1i(separateOcclusion, shaders != null && shaders.terrainSeparateOcclusion() ? 1 : 0);
    }
  }
}
