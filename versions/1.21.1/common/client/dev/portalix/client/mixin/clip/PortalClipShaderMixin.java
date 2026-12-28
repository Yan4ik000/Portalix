package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Program;
import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.portal.clip.PortalClipShaders;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Program.class)
abstract class PortalClipShaderMixin {
  // EffectProgram also calls compileShaderInternal, but post-processing has no world-space clip block.
  @ModifyVariable(method = "compileShader", at = @At("HEAD"), argsOnly = true)
  private static InputStream portalix$clip(InputStream stream, @Local(argsOnly = true) Program.Type type,
      @Local(argsOnly = true, ordinal = 0) String name) throws IOException {
    var id = ResourceLocation.tryParse(name);
    if (id == null || !id.getNamespace().equals("minecraft")) return stream;
    var source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    if (!source.contains("portalix_EntityDistance"))
      source = PortalClipShaders.shader(new MinecraftShaderAbi(id), source, type == Program.Type.VERTEX);
    return new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8));
  }
}
