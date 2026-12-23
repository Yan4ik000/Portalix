package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import dev.portalix.client.portal.clip.PortalClipping;
import java.util.Map;
import java.util.WeakHashMap;
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class SodiumShaderMixin {
  @Shadow protected GlProgram<ChunkShaderInterface> activeProgram;
  @Unique private final Map<GlProgram<?>, SodiumShaderAbi.Bindings> portalix$bindings = new WeakHashMap<>();

  @Inject(method = "begin", at = @At("TAIL"))
  private void portalix$bindClip(CallbackInfo ci) {
    var bindings = portalix$bindings.computeIfAbsent(activeProgram, program ->
        new SodiumShaderAbi.Bindings(PortalClipping.configure(program.handle()),
            GL20C.glGetUniformLocation(program.handle(), SodiumShaderAbi.SEPARATE_OCCLUSION)));
    if (bindings.clipBlock()) PortalClipping.bind();
    int separateOcclusion = bindings.separateOcclusion();
    if (separateOcclusion >= 0) {
      var shaders = ShaderBackend.INSTANCE;
      GL20C.glUniform1i(separateOcclusion, shaders != null && shaders.terrainSeparateOcclusion() ? 1 : 0);
    }
  }
}
