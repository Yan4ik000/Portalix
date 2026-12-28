package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import net.caffeinemc.mods.sodium.client.gl.shader.GlShader;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = GlShader.class, remap = false)
abstract class SodiumShaderSourceMixin {
  @Shadow @Final private Identifier name;

  // Let ShaderLoader and other mods finish preprocessing before upload.
  @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/gl/shader/ShaderWorkarounds;safeShaderSource(ILjava/lang/CharSequence;)V"),
      index = 1)
  private CharSequence portalix$clipShader(CharSequence source) {
    return SodiumShaderAbi.clipLegacy(new MinecraftShaderAbi(name), source);
  }
}
