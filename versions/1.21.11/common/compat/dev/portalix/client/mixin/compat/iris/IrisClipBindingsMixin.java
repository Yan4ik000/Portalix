package dev.portalix.client.mixin.compat.iris;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline.UniformDescription;
import dev.portalix.client.portal.clip.PortalClipping;
import java.util.ArrayList;
import java.util.List;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.programs.FallbackShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GlProgram.class)
abstract class IrisClipBindingsMixin {
  @ModifyVariable(method = "setupUniforms", at = @At("HEAD"), argsOnly = true, ordinal = 0)
  private List<UniformDescription> portalix$clipBinding(List<UniformDescription> uniforms) {
    Object program = this;
    if (!(program instanceof ExtendedShader) && !(program instanceof FallbackShader)) return uniforms;
    var bindings = new ArrayList<>(uniforms);
    bindings.add(PortalClipping.UNIFORM);
    return bindings;
  }
}
