package dev.portalix.portal.query;

import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.query.PortalInteractionPath.Route;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalAttackRange {
  private PortalAttackRange() {}

  // One packet carries both use and attack in 1.21.1. Vanilla has no separate
  // attack range check after canInteractWithEntity, so validate cover for routed hits.
  public static boolean permitsInteraction(Player player, AABB target, double buffer, ServerboundInteractPacket packet) {
    double reach = player.entityInteractionRange() + buffer;
    if (target.distanceToSqr(player.getEyePosition()) < reach * reach
        || PortalTopology.links(player.level()).isEmpty()) return true;
    var action = new Action();
    packet.dispatch(action);
    return !action.attack || PortalInteractionPath.attack(player, target, 0, 0, reach).isPresent();
  }

  private static final class Action implements ServerboundInteractPacket.Handler {
    private boolean attack;

    @Override public void onInteraction(InteractionHand hand) {}
    @Override public void onInteraction(InteractionHand hand, Vec3 point) {}
    @Override public void onAttack() { attack = true; }
  }

  static @Nullable Route damageRoute(Player player, Entity target, ItemStack weapon, double buffer) {
    if (PortalTopology.links(player.level()).isEmpty()) return null;
    return PortalInteractionPath.attack(player, PortalPassagePose.interactionBounds(target),
        0, 0, player.entityInteractionRange() + buffer).orElse(null);
  }
}
