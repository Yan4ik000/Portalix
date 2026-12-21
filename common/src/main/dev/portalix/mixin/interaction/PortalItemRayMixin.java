package dev.portalix.mixin.interaction;

import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.query.PortalRaycast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
abstract class PortalItemRayMixin {
  @Inject(method = "getPlayerPOVHitResult", at = @At("HEAD"), cancellable = true)
  private static void portalix$castThroughPortals(
      Level level, Player player, ClipContext.Fluid fluidMode,
      CallbackInfoReturnable<BlockHitResult> callback) {
    if (level != player.level() || PortalTopology.links(level).isEmpty()) return;
    var pose = PortalEyePose.sample(player);
    var ray = PortalRaycast.castInteraction(
        player, pose.position(), pose.forward().scale(player.blockInteractionRange()),
        ClipContext.Block.OUTLINE, fluidMode);
    if (pose.eyePath().isEmpty() && ray.links().isEmpty()) return;
    if (ray.hit() instanceof BlockHitResult hit) callback.setReturnValue(hit);
  }
}
