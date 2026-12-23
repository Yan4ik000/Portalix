package dev.portalix.client.mixin.compat.iris;

import dev.portalix.client.portal.clip.PortalClipping;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.programs.FallbackShader;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ExtendedShader.class, FallbackShader.class})
abstract class IrisClipBindingsMixin {
  @Unique private Boolean portalix$clipBlock;

  @Inject(method = "apply", at = @At("RETURN"))
  private void portalix$bindClip(CallbackInfo ci) {
    if (portalix$clipBlock == null)
      portalix$clipBlock = PortalClipping.configure(((ShaderInstance) (Object) this).getId());
    if (portalix$clipBlock) PortalClipping.bind();
  }
}
