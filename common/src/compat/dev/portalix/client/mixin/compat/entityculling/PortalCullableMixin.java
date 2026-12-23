package dev.portalix.client.mixin.compat.entityculling;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.client.portal.entity.PortalEntityScenes;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// EntityCulling adds these methods to both classes at the default mixin priority.
@Mixin(value = {Entity.class, BlockEntity.class}, priority = 1100)
abstract class PortalCullableMixin {
  // EntityCulling computes occlusion asynchronously from the primary camera.
  // Publish portal visibility to its normal visible path as well, so switching
  // cameras cannot expose a stale rejection from the previous side of the wall.
  @ModifyVariable(method = "setCulled(Z)V", at = @At("HEAD"), argsOnly = true,
      remap = false, require = 0)
  private boolean portalix$includePortalViews(boolean culled) {
    return culled && !portalix$visibleThroughPortal();
  }

  @ModifyReturnValue(method = {"isCulled()Z", "isOutOfCamera()Z"}, at = @At("RETURN"),
      remap = false, require = 0)
  private boolean portalix$primaryOcclusion(boolean culled) {
    // Primary-camera visibility cannot reject a portal draw. Keep client ticks
    // running for entities that the previous portal frame actually submitted.
    return culled && !PortalSceneManager.isPortalView() && !portalix$visibleThroughPortal();
  }

  @Unique
  private boolean portalix$visibleThroughPortal() {
    return (Object) this instanceof Entity entity && PortalEntityScenes.visibleThroughPortal(entity);
  }
}
