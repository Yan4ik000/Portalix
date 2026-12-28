package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import dev.portalix.client.portal.clip.PortalClipping;
import java.util.Map;
import java.util.WeakHashMap;
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.gl.shader.uniform.GlUniformBlock;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class SodiumShaderMixin {
  @Shadow protected GlProgram<ChunkShaderInterface> activeProgram;

  @Unique private final Map<GlProgram<?>, ClipBinding> portalix$bindings = new WeakHashMap<>();

  @Inject(method = "begin", at = @At("TAIL"))
  private void portalix$bindClip(CallbackInfo ci) {
    var binding = portalix$bindings.computeIfAbsent(activeProgram, program -> {
      var clip = program.bindUniformBlockOptional(PortalClipping.UNIFORM_NAME, 1);
      if (clip == null)
        clip = program.bindUniformBlock("iris_" + PortalClipping.UNIFORM_NAME, 1);
      return new ClipBinding(clip, GL20C.glGetUniformLocation(program.handle(), SodiumShaderAbi.SEPARATE_OCCLUSION));
    });
    binding.clip.bindBufferRange(PortalClipping.uniform());
    if (binding.separateOcclusion >= 0) {
      var shaders = ShaderBackend.INSTANCE;
      GL20C.glUniform1i(binding.separateOcclusion, shaders != null && shaders.terrainSeparateOcclusion() ? 1 : 0);
    }
  }

  @Unique private record ClipBinding(GlUniformBlock clip, int separateOcclusion) {}
}
