package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.compat.iris.IrisPortalShaders;
import java.util.Map;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.pipeline.programs.SodiumPrograms;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SodiumPrograms.class, remap = false)
abstract class IrisSodiumShadersMixin {
  @ModifyReturnValue(method = "transformShaders", at = @At("RETURN"))
  private Map<PatchShaderType, String> portalix$clip(Map<PatchShaderType, String> shaders,
      ProgramSource source, AlphaTest alphaTest, ProgramSet programs, boolean shadow) {
    return IrisPortalShaders.sodium(shaders, shadow);
  }
}
