package dev.portalix.client.mixin.scene;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.portalix.client.particle.PortalPickupParticle;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ItemPickupParticle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(ItemPickupParticle.class)
abstract class PortalPickupRenderMixin {
  @Shadow private int life;
  @Shadow @Final private static int LIFE_TIME;

  @ModifyArgs(method = "render", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
      require = 1, allow = 1)
  private void portalix$sample(Args args, VertexConsumer vertices, Camera camera, float partial) {
    if ((Object) this instanceof PortalPickupParticle routed) {
      var offset = routed.position((life + partial) / LIFE_TIME).subtract(camera.getPosition());
      args.set(1, offset.x);
      args.set(2, offset.y);
      args.set(3, offset.z);
    }
  }
}
