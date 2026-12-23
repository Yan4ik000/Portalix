package dev.portalix.client.mixin.clip;

import dev.portalix.client.portal.clip.PortalClipping;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderInstance.class)
abstract class PortalClipRenderPassMixin {
  @Shadow @Final private int programId;
  @Unique private Boolean portalix$block;

  @Inject(method = "apply", at = @At("RETURN"))
  private void portalix$bind(CallbackInfo ci) {
    if (portalix$block == null) portalix$block = PortalClipping.configure(programId);
    if (portalix$block) PortalClipping.bind();
  }
}
