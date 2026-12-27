package dev.portalix.mixin.traversal;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PortalAvatarDimensionsMixin {
  @ModifyReturnValue(method = "getDefaultDimensions", at = @At("RETURN"))
  private EntityDimensions portalix$dimensions(EntityDimensions normal, Pose pose) {
    var entity = (Player) (Object) this;
    return PortalPassagePose.dimensions(entity, pose, normal, () -> entity.getDefaultDimensions(Pose.STANDING));
  }
}
