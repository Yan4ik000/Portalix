package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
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
abstract class IrisSectionCollectorShadersMixin {
  @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/pipeline/programs/SodiumPrograms;transformShaders(Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;Lnet/irisshaders/iris/gl/blending/AlphaTest;Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;)Ljava/util/Map;"))
  private Map<PatchShaderType, String> portalix$clip(SodiumPrograms shaders, ProgramSource source, AlphaTest alphaTest,
      ProgramSet programs, Operation<Map<PatchShaderType, String>> original, @Local SodiumPrograms.Pass pass) {
    boolean shadow = switch (pass) {
      case SHADOW, SHADOW_CUTOUT, SHADOW_TRANS -> true;
      default -> false;
    };
    return IrisPortalShaders.sodium(original.call(shaders, source, alphaTest, programs), shadow);
  }
}
