package dev.portalix.client.mixin.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.PortalixMod;
import dev.portalix.client.gun.render.GunArm;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerGunPoseMixin extends HumanoidModel<LivingEntity> {
  @Shadow @Final private boolean slim;
  @Unique private GunArm portalix$arm;

  protected PlayerGunPoseMixin(ModelPart root) {
    super(root);
  }

  @Inject(
      method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
      // In 1.21.1 sleeves copy the arm pose during setupAnim.
      at = @At(value = "INVOKE", ordinal = 0,
          target = "Lnet/minecraft/client/model/geom/ModelPart;copyFrom(Lnet/minecraft/client/model/geom/ModelPart;)V"))
  private void portalix$aim(LivingEntity player, float walk, float amount, float age,
      float yaw, float pitch, CallbackInfo ci) {
    portalix$arm = PortalixMod.isPortalix(player.getMainHandItem())
        ? GunArm.of(player.getMainArm() == HumanoidArm.RIGHT, slim) : null;
    if (portalix$arm != null && !player.isVisuallySwimming() && !player.isFallFlying()) {
      ModelPart arm = portalix$arm.right() ? rightArm : leftArm;
      arm.xRot = (float) (-Math.PI / 2) + head.xRot;
      arm.yRot = head.yRot;
      arm.zRot = 0.0F;
    }
  }

  @Override
  public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
    if (portalix$arm == null) {
      super.renderToBuffer(pose, out, light, overlay, color);
      return;
    }
    PlayerModel<?> model = (PlayerModel<?>) (Object) this;
    boolean right = portalix$arm.right();
    portalix$arm.render(null, right ? rightArm : leftArm, right ? model.rightSleeve : model.leftSleeve,
        pose, out, light, overlay, color, () -> super.renderToBuffer(pose, out, light, overlay, color));
  }
}
