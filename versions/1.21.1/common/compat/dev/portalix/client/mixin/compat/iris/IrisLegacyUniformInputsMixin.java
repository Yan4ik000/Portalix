package dev.portalix.client.mixin.compat.iris;

import com.google.common.collect.ImmutableMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.uniforms.custom.CustomUniformFixedInputUniformsHolder;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.FloatCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.IntCachedUniform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CustomUniforms.Builder.class, remap = false)
abstract class IrisLegacyUniformInputsMixin {
  @Shadow @Final private Map<String, ?> variables;
  @Unique private static final Pattern PORTALIX_LEGACY_INPUT =
      Pattern.compile("\\b(?:BIOME_PALE_GARDEN|BIOME_SULFUR_CAVES|BIOME_ICE_CAVES|endFlashIntensity)\\b");
  @Unique private final Set<String> portalix$requested = new HashSet<>();

  // Iris replaces known biome macros before parsing expressions. Leave unrelated
  // inputs, including misspelled biome names, to its normal diagnostics.
  @Inject(method = "addVariable", at = @At("HEAD"))
  private void portalix$recordInputs(String type, String name, String expression,
      boolean uniform, CallbackInfo callback) {
    var matcher = PORTALIX_LEGACY_INPUT.matcher(expression);
    while (matcher.find()) portalix$requested.add(matcher.group());
  }

  // The same builder serves the main view and every portal pipeline. Provide
  // missing inputs to this build only. Biome IDs start at zero on 1.21.1.
  @ModifyVariable(method = "build(Lnet/irisshaders/iris/uniforms/custom/CustomUniformFixedInputUniformsHolder;)" +
      "Lnet/irisshaders/iris/uniforms/custom/CustomUniforms;", at = @At("HEAD"), argsOnly = true)
  private CustomUniformFixedInputUniformsHolder portalix$legacyInputs(CustomUniformFixedInputUniformsHolder inputs) {
    if (portalix$requested.isEmpty()) return inputs;
    var values = ImmutableMap.<String, CachedUniform>builder();
    for (var input : inputs.getAll()) values.put(input.getName(), input);
    for (var name : portalix$requested) {
      if (variables.containsKey(name) || inputs.containsKey(name)) continue;
      values.put(name, name.startsWith("BIOME_")
          ? new IntCachedUniform(name, UniformUpdateFrequency.ONCE, () -> -1)
          : new FloatCachedUniform(name, UniformUpdateFrequency.ONCE, () -> 0));
    }
    return new CustomUniformFixedInputUniformsHolder(values.build());
  }
}
