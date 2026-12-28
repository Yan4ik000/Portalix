package dev.portalix.client.mixin.carry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.PortalixClient;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecartRenderer.class)
abstract class HeldMinecartRendererMixin {
  @ModifyExpressionValue(
      method = "render(Lnet/minecraft/world/entity/vehicle/AbstractMinecart;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at = @At(value = "INVOKE",
          target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getPos(DDD)Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$railPosition(Vec3 position, AbstractMinecart cart) {
    return PortalixClient.carryController().predicted(cart) ? null : position;
  }
}
