package dev.portalix.mixin.projectile;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.portal.query.PortalWeaponTrace;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Projectile.class)
abstract class ProjectileAimDeflectionMixin {
  @WrapOperation(method = "deflect", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/projectile/ProjectileDeflection;deflect(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/phys/Vec3;)V"),
      require = 1, allow = 1)
  private void portalix$aimDeflection(ProjectileDeflection deflection, Projectile projectile,
      @Nullable Entity deflector, RandomSource random, Vec3 power, Operation<Void> original) {
    original.call(deflection, projectile, deflector, random, power);
    if (deflection == ProjectileDeflection.AIM_DEFLECT)
      PortalWeaponTrace.aimDeflectedProjectile(deflector, projectile);
  }
}
