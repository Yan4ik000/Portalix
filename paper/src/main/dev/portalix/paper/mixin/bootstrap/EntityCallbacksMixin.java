package dev.portalix.paper.mixin.bootstrap;

import dev.portalix.server.PortalServerEvents;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
abstract class EntityCallbacksMixin {
  @Inject(method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
  private void portalix$removed(Entity entity, CallbackInfo ci) {
    PortalServerEvents.entityRemoved(entity, entity.level());
  }
}
