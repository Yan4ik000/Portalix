package dev.portalix.mixin.projectile;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Projectile.class)
public abstract class ProjectilePortalStateMixin implements ProjectilePortalMovement.Access {
  @Shadow private boolean leftOwner;

  @Override
  public void portalix$leaveOwner() {
    leftOwner = true;
  }

  @ModifyExpressionValue(method = "canHitEntity", at = @At(value = "FIELD",
      target = "Lnet/minecraft/world/entity/projectile/Projectile;leftOwner:Z"), require = 1, allow = 1)
  private boolean portalix$outsideLaunchSpace(boolean left) {
    var projectile = (Projectile) (Object) this;
    return left || PortalRaycast.atProjectileExit(projectile)
        || projectile.level().isClientSide() && EntityPortalState.of(projectile).lastCrossing() != null;
  }

  @Unique
  private final ProjectilePortalMovement.State portalix$projectile =
      new ProjectilePortalMovement.State();

  @Override
  public ProjectilePortalMovement.State portalix$projectileState() {
    return portalix$projectile;
  }
}
