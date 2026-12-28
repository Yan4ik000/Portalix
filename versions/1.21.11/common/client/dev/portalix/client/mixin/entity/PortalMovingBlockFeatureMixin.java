package dev.portalix.client.mixin.entity;

import com.google.common.collect.Lists;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.portal.entity.PortalEntityClipping;
import dev.portalix.client.portal.entity.PortalEntitySubmission;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeStorage.MovingBlockSubmit;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockFeatureRenderer.class)
abstract class PortalMovingBlockFeatureMixin {
  @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/SubmitNodeCollection;getMovingBlockSubmits()Ljava/util/List;"))
  private List<MovingBlockSubmit> portalix$movingBlocks(List<MovingBlockSubmit> submits) {
    // Fabric API consumes the iterator in its own callback before the vanilla loop runs.
    // Select the plane as each submit is read, whichever renderer consumes it.
    if (submits.isEmpty()) return submits;
    return Lists.transform(submits, submit -> {
      PortalEntityClipping.rendering(((PortalEntitySubmission) (Object) submit).portalix$clipMask());
      return submit;
    });
  }
}
