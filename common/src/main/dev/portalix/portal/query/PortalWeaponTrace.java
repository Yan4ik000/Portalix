package dev.portalix.portal.query;

import com.mojang.datafixers.util.Either;
import dev.portalix.compat.java.ScopedValue;
import dev.portalix.compat.minecraft.WeaponHitQuery;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalWeaponTrace {
  private static final ScopedValue<AttackFrame> ATTACK = ScopedValue.newInstance();

  private final BlockHitResult block;
  private final LinkedHashMap<EntityHitResult, PortalInteractionPath.Route> hits = new LinkedHashMap<>();

  private PortalWeaponTrace(BlockHitResult block) {
    this.block = block;
  }

  public static @Nullable PortalWeaponTrace cast(Entity source, AttackRange attackRange,
      Predicate<Entity> matching, ClipContext.Block blocks) {
    if (!(source instanceof Player) || PortalTopology.links(source.level()).isEmpty()) return null;
    Vec3 look = source.getHeadLookAngle();
    double minimum = attackRange.effectiveMinRange(source);
    double maximum = attackRange.effectiveMaxRange(source)
        + Math.max(0, source.getKnownMovement().dot(look));
    if (maximum < minimum) return null;
    var eye = PortalEyePose.sample(source);
    for (var link : eye.eyePath()) look = link.transform().vector(look);
    var path = PortalRaycast.castInteraction(source, eye.position(), look.scale(maximum), blocks,
        eye.eyePath().isEmpty());
    if (path == null) return null;

    var trace = new PortalWeaponTrace((BlockHitResult) path.hit());
    var seen = new HashSet<Entity>();
    double travelled = 0;
    for (int leg = 0; leg < path.segments().size(); leg++) {
      var segment = path.segments().get(leg);
      double length = segment.from().distanceTo(segment.to());
      double skip = Math.max(0, minimum - travelled);
      if (skip <= length) {
        Vec3 start = length == 0 ? segment.from() : segment.from().lerp(segment.to(), skip / length);
        for (var hit : WeaponHitQuery.entities(source, start, segment.to(), matching,
            attackRange.hitboxMargin(), blocks)) {
          if (seen.add(hit.getEntity())) {
            double distance = travelled + segment.from().distanceTo(hit.getLocation());
            trace.hits.put(hit, PortalInteractionPath.route(eye, path.links().subList(0, leg), distance));
          }
        }
      }
      travelled += length;
    }
    return trace;
  }

  public Either<BlockHitResult, Collection<EntityHitResult>> targets() {
    return hits.isEmpty() ? Either.left(block) : Either.right(hits.keySet());
  }

  public Vec3 targetMotion(EntityHitResult hit, Vec3 motion) {
    var route = hits.get(hit);
    if (route != null)
      for (var link : route.links().reversed()) motion = link.transform().inverse().vector(motion);
    return motion;
  }

  public static boolean stab(@Nullable PortalWeaponTrace trace, EntityHitResult hit, Entity attacker,
      Entity target, BooleanSupplier attack) {
    if (trace == null || !(attacker instanceof Player player)) return attack.getAsBoolean();
    var frame = new AttackFrame(player, target, trace.hits.get(hit));
    return ScopedValue.where(ATTACK, frame).call(attack::getAsBoolean);
  }

  public static void aimDeflectedProjectile(@Nullable Entity deflector, Projectile projectile) {
    if (!(deflector instanceof Player player)) return;
    var attack = frame(player, projectile);
    var route = attack == null ? null : attack.route();
    if (route == null || route.links().isEmpty()) return;
    Vec3 motion = projectile.getDeltaMovement();
    for (var link : route.links()) motion = link.transform().vector(motion);
    projectile.setDeltaMovement(motion);
  }

  static @Nullable AttackFrame frame(Player attacker, Entity target) {
    if (!ATTACK.isBound()) return null;
    var frame = ATTACK.get();
    return frame.attacker() == attacker && frame.target() == target ? frame : null;
  }

  record AttackFrame(Player attacker, Entity target, PortalInteractionPath.@Nullable Route route) {}
}
