package dev.portalix.client.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.client.portal.PortalMousePicking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class PortalClientAttackMixin {
  @Shadow public HitResult hitResult;

  @WrapOperation(method = "startAttack", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/item/component/AttackRange;isInRange(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;)Z"),
      require = 1, allow = 1)
  private boolean portalix$attackSelectedTarget(AttackRange range, LivingEntity player, Vec3 position,
      Operation<Boolean> original) {
    return original.call(range, player, PortalMousePicking.attackPosition(hitResult, position));
  }
}
