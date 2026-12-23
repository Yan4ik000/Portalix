package dev.portalix.client.mixin.gun;

import dev.portalix.PortalixMod;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerGunPoseMixin {
  @Inject(
      method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
      // In 1.21.1 sleeves copy the arm pose during setupAnim.
      at = @At(value = "INVOKE", ordinal = 0,
          target = "Lnet/minecraft/client/model/geom/ModelPart;copyFrom(Lnet/minecraft/client/model/geom/ModelPart;)V"))
  private void portalix$aim(LivingEntity player, float walk, float amount, float age,
      float yaw, float pitch, CallbackInfo ci) {
    if (PortalixMod.isPortalix(player.getMainHandItem())
        && !player.isVisuallySwimming()
        && !player.isFallFlying()) {
      PlayerModel<?> model = (PlayerModel<?>) (Object) this;
      ModelPart arm = player.getMainArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
      arm.xRot = (float) (-Math.PI / 2) + model.head.xRot;
      arm.yRot = model.head.yRot;
      arm.zRot = 0.0F;
    }
  }
}
