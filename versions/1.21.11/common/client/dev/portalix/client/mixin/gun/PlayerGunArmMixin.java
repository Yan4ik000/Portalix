package dev.portalix.client.mixin.gun;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.gun.render.GunArm;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Model.class)
abstract class PlayerGunArmMixin {
  @WrapOperation(
      method = "renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
  private void portalix$drawArm(ModelPart root, PoseStack pose, VertexConsumer out,
      int light, int overlay, int color, Operation<Void> original) {
    if ((Object) this instanceof PlayerModel player && player instanceof GunArm.Pose holder) {
      var arm = holder.portalix$gunArm();
      if (arm != null) {
        boolean right = arm.right();
        arm.render(root, right ? player.rightArm : player.leftArm, right ? player.rightSleeve : player.leftSleeve,
            pose, out, light, overlay, color, () -> original.call(root, pose, out, light, overlay, color));
        return;
      }
    }
    original.call(root, pose, out, light, overlay, color);
  }
}
