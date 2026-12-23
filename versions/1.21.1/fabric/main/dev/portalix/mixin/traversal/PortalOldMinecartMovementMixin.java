package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import dev.portalix.portal.traversal.EntityPortalState;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractMinecart.class)
abstract class PortalOldMinecartMovementMixin {
  @Inject(method = "moveAlongTrack", at = @At("HEAD"))
  private void portalix$begin(CallbackInfo ci,
      @Share("crossing") LocalLongRef crossing) {
    crossing.set(EntityPortalState.of((AbstractMinecart) (Object) this).crossingSequence());
  }

  @Inject(method = "moveAlongTrack", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
      shift = At.Shift.AFTER), cancellable = true)
  private void portalix$crossed(CallbackInfo ci,
      @Share("crossing") LocalLongRef crossing) {
    // The rest of this step still refers to the entrance rail and would overwrite exit motion.
    if (EntityPortalState.of((AbstractMinecart) (Object) this).crossingSequence() != crossing.get()) ci.cancel();
  }
}
