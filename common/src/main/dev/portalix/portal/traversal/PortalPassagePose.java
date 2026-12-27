package dev.portalix.portal.traversal;

import dev.portalix.compat.java.ScopedValue;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.compat.minecraft.Vectors;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.server.portal.PlayerPortalMoveState;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class PortalPassagePose {
  // Measuring the visible body on a projectile worker must not expand the player's
  // physical dimensions on the thread ticking the player.
  private static final ScopedValue<Entity> MEASURING = ScopedValue.newInstance();
  private static final ScopedValue<AABB> INTERACTION_QUERY = ScopedValue.newInstance();

  private PortalPassagePose() {}

  public interface Access {
    float portalix$poseScale();

    void portalix$poseScale(float scale);
  }

  public interface NetworkAccess {
    boolean portalix$acceptPoseScale(float scale);
  }

  public static boolean acceptNetworkScale(Player player, float scale) {
    return !(player instanceof NetworkAccess access) || access.portalix$acceptPoseScale(scale);
  }

  public static boolean compact(Entity entity) {
    return scale(entity) < 1;
  }

  public static void set(Entity entity, boolean compact) {
    set(entity, compact ? .5f : 1);
  }

  public static float scale(Entity entity) {
    return entity instanceof Access access ? access.portalix$poseScale() : 1;
  }

  public static void set(Entity entity, float scale) {
    if (entity instanceof Access access) access.portalix$poseScale(scale);
  }

  public static void enter(Entity entity, PortalLink link) {
    set(entity, Math.min(scale(entity), passageScale(entity, link)));
  }

  private static float passageScale(Entity entity, PortalLink link) {
    if (!required(entity, link)) return 1;
    EntityDimensions normal = uncompressedDimensions(entity, Pose.STANDING);
    EntityDimensions source = uncompressedDimensions(entity, entity.getPose());
    Vec3 sourceUp = link.transform().inverse().vector(Vectors.Y_AXIS);
    double preferred =
        Math.min(
            source.height(),
            2 * PortalAperture.supportRadius(source.makeBoundingBox(Vec3.ZERO), sourceUp));
    double height = PortalAperture.passageHeight(link.exit().endpoint(), normal.width(), preferred);
    if (height > 0) {
      return height < normal.height() ? Math.nextDown((float) (height / normal.height())) : 1;
    }
    return 1;
  }

  public static void changed(Entity entity) {
    float eyeHeight = entity.getEyeHeight();
    EntityPortalState.of(entity).poseStarted = clock(entity);
    entity.refreshDimensions();
    EntityPortalState.of(entity).eyeHeightChanged(eyeHeight, entity.getEyeHeight());
  }

  public static EntityDimensions dimensions(
      Entity entity, Pose pose, EntityDimensions normal, Supplier<EntityDimensions> standingDimensions) {
    if (pose != Pose.STANDING && pose != Pose.CROUCHING) return normal;
    if (!compact(entity) || MEASURING.orElse(null) == entity) return normal;
    EntityDimensions standing = pose == Pose.CROUCHING
        ? ScopedValue.where(MEASURING, entity).call(standingDimensions)
        : normal;
    float scale = scale(entity);
    return standing.scale(1, scale).withEyeHeight(standing.eyeHeight() * scale * (28f / 32));
  }

  public static EntityDimensions interactionDimensions(Entity entity) {
    // Passage compression belongs to movement and the camera, not to the visible body.
    return uncompressedDimensions(entity, entity.getPose());
  }

  private static EntityDimensions uncompressedDimensions(Entity entity, Pose pose) {
    return ScopedValue.where(MEASURING, entity).call(() -> entity.getDimensions(pose));
  }

  public static AABB interactionBounds(Entity entity) {
    return interactionBounds(entity, entity.getBoundingBox());
  }

  public static AABB interactionBounds(Entity entity, AABB bounds) {
    return compact(entity)
        ? bounds.minmax(interactionDimensions(entity).makeBoundingBox(entity.position()))
        : bounds;
  }

  public static <T> T queryInteractionBounds(AABB bounds, Supplier<T> query) {
    return ScopedValue.where(INTERACTION_QUERY, bounds).call(query);
  }

  public static boolean isInteractionQuery(AABB bounds) {
    return INTERACTION_QUERY.orElse(null) == bounds;
  }

  public static boolean required(Entity entity, PortalLink link) {
    if (!(entity instanceof Player)
        || entity.isPassenger()
        || entity.getPose() != Pose.STANDING && entity.getPose() != Pose.CROUCHING) return false;

    return link.exit().endpoint().normal().y > .1
        || link.transform().vector(Vectors.Y_AXIS).y < 1 - 1e-7;
  }

  public static Boolean fitsThroughPortal(Entity entity, AABB body) {
    if (PortalTopology.links(entity.level()).isEmpty()) return null;
    var link =
        PortalEntityCollisions.intersectingPortal(
            entity,
            body.minmax(entity.getBoundingBox()),
            Vec3.ZERO,
            entity.getBoundingBox().getCenter());
    if (link == null) return null;
    // Resizing cannot cross the portal plane; only movement can change the occupied space.
    return PortalAperture.signedDistance(link.entrance().endpoint(), body.getCenter())
            >= -PortalAperture.PLANE_EPSILON
        && !PortalCollisionWorld.query(entity, link, body).intersects(body);
  }

  public static void tick(Player player) {
    EntityPortalState.of(player).cameraHistory().discardThrough(player.tickCount - 1);
    if (!compact(player) || player.level().isClientSide() && !EntityMotion.locallyControlled(player))
      return;
    var state = EntityPortalState.of(player);
    if (clock(player) - state.poseStarted < 4) return;
    EntityDimensions standing = uncompressedDimensions(player, player.getPose());
    Vec3 feet = player.position();
    var hull = standing.makeBoundingBox(feet).deflate(1e-7);
    var last = state.lastCrossing();
    if (!player.onGround()
        && last != null
        && PortalTopology.links(player.level()).contains(last.link())) {
      var exit = last.link().exit().endpoint();

      if (exit.normal().y > .1
          && PortalAperture.touches(exit, hull)
          && PortalAperture.signedDistance(exit, hull.getCenter())
              < PortalAperture.supportRadius(hull, exit.normal())) return;
    }
    var link = PortalEntityCollisions.intersectingPortal(player, hull, Vec3.ZERO);
    boolean blocked =
        link == null
            ? !player.level().noCollision(player, hull)
            : PortalCollisionWorld.query(player, link, hull).intersects(hull);
    if (blocked) return;
    Vec3 oldEye = player.getEyePosition();
    set(player, false);
    state.cameraHistory().shifted(player.tickCount, oldEye.subtract(player.getEyePosition()));
  }

  static int clock(Entity entity) {
    return entity instanceof ServerPlayer player
        ? PlayerPortalMoveState.of(player).clientTick()
        : entity.tickCount;
  }
}
