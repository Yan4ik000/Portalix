package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.query.PortalInteractionPath;
import java.util.function.ToDoubleFunction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(AttackRange.class)
abstract class PortalAttackRangeMixin {
  @ModifyArg(method = "isInRange(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;D)Z",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/item/component/AttackRange;isInRange(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/ToDoubleFunction;D)Z"),
      index = 1, require = 1, allow = 1)
  private ToDoubleFunction<Vec3> portalix$attackDistance(ToDoubleFunction<Vec3> original,
      @Local(argsOnly = true) LivingEntity attacker, @Local(argsOnly = true) AABB target,
      @Local(argsOnly = true) double buffer) {
    if (!(attacker instanceof Player player) || PortalTopology.links(player.level()).isEmpty()) return original;
    var range = (AttackRange) (Object) this;
    return eye -> PortalInteractionPath.attackDistanceSquared(player, range, target, buffer, original.applyAsDouble(eye));
  }
}
