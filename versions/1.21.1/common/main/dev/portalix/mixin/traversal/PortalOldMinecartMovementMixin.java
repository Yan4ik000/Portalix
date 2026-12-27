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

  // NeoForge moves the same rail step into moveMinecartOnRail.
  @Inject(method = "moveAlongTrack", at = {
      @At(value = "INVOKE", shift = At.Shift.AFTER,
          target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"),
      @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
          target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;moveMinecartOnRail(Lnet/minecraft/core/BlockPos;)V")
  }, cancellable = true, require = 1, allow = 1)
  private void portalix$crossed(CallbackInfo ci,
      @Share("crossing") LocalLongRef crossing) {
    // The rest of this step still refers to the entrance rail and would overwrite exit motion.
    if (EntityPortalState.of((AbstractMinecart) (Object) this).crossingSequence() != crossing.get()) ci.cancel();
  }
}
