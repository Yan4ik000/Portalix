package dev.portalix.client.mixin.clip;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.shaders.ShaderType;
import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.portal.clip.PortalClipShaders;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
public abstract class PortalClipShaderMixin {
  @ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"))
  private String portalix$clip(String source, Identifier id, ShaderType type) {
    return PortalClipShaders.shader(new MinecraftShaderAbi(id), source, type == ShaderType.VERTEX);
  }
}
