package dev.portalix.portal.query;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalAttackDamageSource extends DamageSource {
  private static final ScopedValue<Knockback> SHIELD_BLOCK = ScopedValue.newInstance();
  private final Vec3 position;
  private final float yaw;
  private final PortalInteractionPath.Route route;

  private PortalAttackDamageSource(
      DamageSource original, Vec3 position, float yaw, PortalInteractionPath.Route route) {
    super(original.typeHolder(), original.getDirectEntity(), original.getEntity());
    this.position = position;
    this.yaw = yaw;
    this.route = route;
  }

  public static DamageSource throughPortal(
      Player player, Entity target, ItemStack weapon, DamageSource original) {
    var route = PortalAttackRange.damageRoute(player, target, weapon, 3);
    if (route == null || route.links().isEmpty()) return original;
    float yaw = player.getYRot();
    float pitch = 0;
    for (var link : route.links()) {
      var angles = PortalLookAngles.transform(link.transform(), yaw, pitch);
      yaw = angles.yaw();
      pitch = angles.pitch();
    }
    Vec3 origin = original.getSourcePosition();
    Vec3 position = route.point(origin == null ? player.position() : origin);
    return new PortalAttackDamageSource(original, position, yaw, route);
  }

  public float yaw() {
    return yaw;
  }

  // On older versions blockedByItem only receives the defender, losing the damage source.
  public static void block(LivingEntity attacker, LivingEntity defender, DamageSource source, Runnable action) {
    ScopedValue.where(SHIELD_BLOCK, new Knockback(attacker, defender, source)).run(action);
  }

  public static @Nullable Vec3 shieldOrigin(LivingEntity attacker, LivingEntity defender) {
    var block = SHIELD_BLOCK.orElse(null);
    var portal = block == null ? null : block.portalSource(attacker, defender);
    return portal == null ? null : portal.position;
  }

  public record Knockback(LivingEntity attacker, Entity target, DamageSource source) {
    public @Nullable PortalAttackDamageSource portalSource(LivingEntity attacker, Entity target) {
      return this.attacker == attacker && this.target == target
          && source instanceof PortalAttackDamageSource portal ? portal : null;
    }
  }

  public double distanceToSqr(Entity target) {
    if (!route.visible(PortalPassagePose.interactionBounds(target)))
      return Double.POSITIVE_INFINITY;
    return position.distanceToSqr(target.position());
  }

  @Override
  public Vec3 getSourcePosition() {
    return position;
  }

  @Override
  public Vec3 sourcePositionRaw() {
    return position;
  }
}
