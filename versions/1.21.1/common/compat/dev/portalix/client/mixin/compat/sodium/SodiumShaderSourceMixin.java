package dev.portalix.client.mixin.compat.sodium;

import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import net.caffeinemc.mods.sodium.client.gl.shader.GlShader;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = GlShader.class, remap = false)
abstract class SodiumShaderSourceMixin {
  @Shadow @Final private ResourceLocation name;

  // 0.6 takes a String, 0.8 takes ParsedShader. Both submit expanded GLSL here.
  @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target =
      "Lnet/caffeinemc/mods/sodium/client/gl/shader/ShaderWorkarounds;safeShaderSource(ILjava/lang/CharSequence;)V"),
      index = 1)
  private CharSequence portalix$clipShader(CharSequence source) {
    return SodiumShaderAbi.clipLegacy(new MinecraftShaderAbi(name), source);
  }
}
