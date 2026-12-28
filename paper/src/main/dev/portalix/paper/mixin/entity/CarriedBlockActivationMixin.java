package dev.portalix.paper.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.carry.CarriedBlock;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class CarriedBlockActivationMixin {
  // Like FallingBlockEntity, a released block needs gravity and landing ticks even
  // when its owner is on the other side of a portal, outside Paper's activation range.
  @ModifyExpressionValue(method = "<init>", at = {
      @At(value = "INVOKE", target = "Lorg/spigotmc/ActivationRange;initializeEntityActivationState"
          + "(Lnet/minecraft/world/entity/Entity;Lorg/spigotmc/SpigotWorldConfig;)Z"),
      @At(value = "INVOKE", target = "Lio/papermc/paper/entity/activation/ActivationRange;initializeEntityActivationState"
          + "(Lnet/minecraft/world/entity/Entity;Lorg/spigotmc/SpigotWorldConfig;)Z"),
      @At(value = "INVOKE", target = "Lio/papermc/paper/entity/activation/ActivationRange;initializeEntityActivationState"
          + "(Lnet/minecraft/world/entity/Entity;Lio/papermc/paper/configuration/WorldConfiguration;)Z")
  }, require = 1, allow = 1)
  private boolean portalix$activeBlock(boolean active) {
    return active || (Object) this instanceof CarriedBlock;
  }
}
