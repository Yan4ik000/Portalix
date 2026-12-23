package dev.portalix.client.mixin.traversal;

import dev.portalix.client.portal.RemotePortalInterpolation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Shulker.class)
abstract class PortalShulkerPassengerMixin extends AbstractGolem
    implements RemotePortalInterpolation.Attachment {
  @Shadow private BlockPos clientOldAttachPosition;
  @Shadow private int clientSideTeleportInterpolation;

  protected PortalShulkerPassengerMixin(EntityType<? extends AbstractGolem> type, Level level) {
    super(type, level);
  }

  @Override
  public void portalix$clearAttachAnimation() {
    // The portal playback has already rebased the model across both attachment blocks.
    clientOldAttachPosition = null;
    clientSideTeleportInterpolation = 0;
  }

  @Inject(method = "lerpTo", at = @At("HEAD"), cancellable = true)
  private void portalix$followVehicle(double x, double y, double z, float yaw, float pitch,
      int steps, CallbackInfo callback) {
    var route = RemotePortalInterpolation.of(this);
    if (route == null || !route.active() && route.pendingCrossings().isEmpty()) return;
    if (!isPassenger()) {
      route.cancel();
      return;
    }
    // Shulker normally snaps. During a mounted crossing let the vehicle drive
    // the same living interpolation step that advances all its other riders.
    super.lerpTo(x, y, z, yaw, pitch, steps);
    callback.cancel();
  }
}
