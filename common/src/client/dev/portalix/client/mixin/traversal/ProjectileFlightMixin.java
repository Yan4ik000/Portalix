package dev.portalix.client.mixin.traversal;

import dev.portalix.client.portal.ClientProjectileMovement;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ProjectileFlightMixin {
  @Inject(method = "tickNonPassenger", at = @At("RETURN"))
  private void portalix$afterTick(Entity entity, CallbackInfo ci) {
    if (entity instanceof Projectile) ClientProjectileMovement.afterTick(entity);
  }
}
