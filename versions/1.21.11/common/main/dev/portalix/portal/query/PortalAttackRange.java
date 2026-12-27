package dev.portalix.portal.query;

import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.query.PortalInteractionPath.Route;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class PortalAttackRange {
  private PortalAttackRange() {}

  static @Nullable Route damageRoute(Player player, Entity target, ItemStack weapon, double buffer) {
    var frame = PortalWeaponTrace.frame(player, target);
    if (frame != null) return frame.route();
    if (PortalTopology.links(player.level()).isEmpty()) return null;
    AttackRange range = weapon.get(DataComponents.ATTACK_RANGE);
    if (range == null) range = AttackRange.defaultFor(player);
    float margin = range.hitboxMargin();
    return PortalInteractionPath.attack(player, PortalPassagePose.interactionBounds(target), margin,
        range.effectiveMinRange(player) - margin - buffer,
        range.effectiveMaxRange(player) + margin + buffer).orElse(null);
  }

  public static double distanceSquared(Player player, AttackRange range, AABB target,
      double buffer, double direct) {
    float margin = range.hitboxMargin();
    double minimum = range.effectiveMinRange(player) - margin - buffer;
    double maximum = range.effectiveMaxRange(player) + margin + buffer;
    double distance = Math.sqrt(direct);
    if (distance >= minimum && distance <= maximum) return direct;
    var route = PortalInteractionPath.attack(player, target, margin, minimum, maximum);
    if (route.isEmpty()) return direct;
    double routed = route.get().distance();
    return routed * routed;
  }
}
