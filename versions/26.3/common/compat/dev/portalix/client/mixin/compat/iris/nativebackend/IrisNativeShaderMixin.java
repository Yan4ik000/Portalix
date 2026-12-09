package dev.portalix.client.mixin.compat.iris.nativebackend;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.iris.IrisPortalShaders;
import dev.portalix.client.portal.clip.PortalClipping;
import java.util.EnumMap;
import java.util.Map;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ExtendedShader.class)
abstract class IrisNativeShaderMixin {
  @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target =
      "Lnet/irisshaders/iris/pipeline/transform/WorldShaderTransformer;patchMatrices(Ljava/util/Map;Z)Ljava/util/Map;"), index = 0)
  private Map<PatchShaderType, String> portalix$clip(Map<PatchShaderType, String> stages,
      @Local(argsOnly = true) ShaderKey key, @Local(argsOnly = true) ProgramDirectives directives) {
    var program = IrisPortalShaders.program(stages.get(PatchShaderType.VERTEX), stages.get(PatchShaderType.GEOMETRY),
        stages.get(PatchShaderType.TESS_CONTROL), stages.get(PatchShaderType.TESS_EVAL), stages.get(PatchShaderType.FRAGMENT),
        key, directives == null && key.patch != Patch.SODIUM, false);
    var patched = new EnumMap<PatchShaderType, String>(stages);
    patched.put(PatchShaderType.VERTEX, program.vertex());
    patched.put(PatchShaderType.FRAGMENT, program.fragment());
    if (program.geometry() != null) patched.put(PatchShaderType.GEOMETRY, program.geometry());
    if (program.evaluation() != null) patched.put(PatchShaderType.TESS_EVAL, program.evaluation());
    return patched;
  }

  @WrapOperation(method = "apply", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
  private Object portalix$bindClip(Map<?, ?> resources, Object key, Operation<Object> original) {
    return PortalClipping.UNIFORM_NAME.equals(key) ? PortalClipping.uniform() : original.call(resources, key);
  }
}
