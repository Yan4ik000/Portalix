package dev.portalix.client.mixin.traversal;

import dev.portalix.client.portal.RemotePortalInterpolation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class PortalInterpolationMixin implements RemotePortalInterpolation.Storage {
  @Unique private RemotePortalInterpolation portalix$path;

  @Override
  public RemotePortalInterpolation portalix$interpolation() {
    if (portalix$path == null) portalix$path = new RemotePortalInterpolation((Entity) (Object) this);
    return portalix$path;
  }

  @Override
  public @Nullable RemotePortalInterpolation portalix$existingInterpolation() {
    return portalix$path;
  }

  @Inject(method = "lerpPositionAndRotationStep", at = @At("HEAD"), cancellable = true)
  private void portalix$step(int count, double x, double y, double z, double yaw, double pitch, CallbackInfo ci) {
    if (portalix$path == null || !portalix$path.active()) return;
    portalix$path.tick(count, new Vec3(x, y, z), (float) yaw, (float) pitch);
    ci.cancel();
  }
}
