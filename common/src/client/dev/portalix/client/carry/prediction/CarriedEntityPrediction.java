package dev.portalix.client.carry.prediction;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.carry.CarryFollowMotion;
import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunPermissions;
import dev.portalix.network.carry.CarryGrabPayload;
import dev.portalix.network.carry.CarryReleasePayload;
import dev.portalix.network.carry.CarryStatePayload;
import dev.portalix.portal.PortalLink;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class CarriedEntityPrediction {
  public enum Phase {
    VANILLA,
    LOCAL_HOLD,
    RELEASING,
    REMOTE_HOLD,
    FLIGHT,
    SETTLING
  }

  private final Entity entity;
  private CarryInterpolation visual;
  private Phase phase = Phase.VANILLA;
  private long generation;
  private long serverTick = Long.MIN_VALUE;
  private int ownerId = -1;
  private UUID ownerUuid;
  private boolean released;
  private boolean localOwner;
  private CarryFollowMotion hold;
  private CarryPlayback playback;
  private CarryPositionCorrection settleCorrection;

  public CarriedEntityPrediction(Entity entity) {
    this.entity = entity;
  }

  public Entity entity() {
    return entity;
  }

  public Phase phase() {
    return phase;
  }

  public int ownerId() {
    return ownerId;
  }

  public UUID ownerUuid() {
    return ownerUuid;
  }

  public Quaternionf rotation() {
    return visual.rotation();
  }

  public boolean grab(CarryGrabPayload grab, boolean local, double now, float partial) {
    if (!matches(grab.entityId(), grab.entityUuid()) || grab.generation() < generation) return false;
    if (grab.generation() == generation) {
      if (released || grab.tick() < serverTick || grab.ownerId() != ownerId
          || ownerUuid == null || !ownerUuid.equals(grab.ownerUuid())) return false;
      if (hold != null && !CarryBindings.route(entity).equals(grab.route()))
        hold.reset(grab.velocity().scale(1 / GunFireTiming.TICK_SECONDS));
      if (hold != null || phase == Phase.REMOTE_HOLD) return true;
    }
    generation = grab.generation();
    serverTick = grab.tick();
    ownerId = grab.ownerId();
    ownerUuid = grab.ownerUuid();
    released = false;
    localOwner = local;
    startHold(grab.position(), grab.velocity(), now, partial);
    return true;
  }

  private void startHold(Vec3 position, Vec3 velocity, double now, float partial) {
    capture(now, partial);
    settleCorrection = null;
    if (localOwner) {
      hold = new CarryFollowMotion(velocity.scale(1 / GunFireTiming.TICK_SECONDS));
      playback = null;
      phase = Phase.LOCAL_HOLD;
    } else {
      hold = null;
      playback = new CarryPlayback(serverTick, center(position), velocity, false, now, visual.inputPosition());
      phase = Phase.REMOTE_HOLD;
    }
  }

  public void requestRelease() {
    // The server decides the impulse. Later turns of the camera must no longer
    // steer the body while that decision is in flight.
    if (phase == Phase.LOCAL_HOLD) phase = Phase.RELEASING;
  }

  public void confirmHold(double now) {
    if (phase != Phase.RELEASING) return;
    visual.stop(now);
    hold.reset(Vec3.ZERO);
    phase = Phase.LOCAL_HOLD;
  }

  public void advance(Player holder, double now, float partial) {
    if (entity instanceof CarriedBlock block && !CarriedBlockHandoff.ready(block)) {
      visual.stop(now);
      return;
    }
    var route = CarryBindings.resolve(entity);
    if (route == null) {
      suspend(now, partial);
      return;
    }
    visual.follow(hold, CarryAnchor.holdTarget(holder, partial), route, now);
  }

  public void update(CarryStatePayload update, double now, float partial) {
    if (!matches(update.entityId(), update.entityUuid()) || update.generation() < generation) return;
    if (update.generation() == generation) {
      if (update.tick() < serverTick || update.tick() == serverTick && !update.released()
          || released && (phase != Phase.FLIGHT || !update.released())) return;
    } else if (!update.released()) return;

    if (update.released() && (update.generation() > generation || !released)) {
      startFlight(update.generation(), update.tick(), update.position(), update.velocity(), now, partial);
    } else {
      serverTick = update.tick();
      // A server tick identifies an older holder pose, not the current local input.
      // Keep simulating the visible hold from the camera until ownership changes.
      if (hold != null) return;
      if (playback == null) {
        if (ownerId >= 0 && entity.level().getEntity(ownerId) instanceof Player owner
            && owner.getUUID().equals(ownerUuid) && GunPermissions.canCarry(owner)
            && CarryBindings.holderId(entity) == ownerId && CarryBindings.resolve(entity) != null)
          startHold(update.position(), update.velocity(), now, partial);
        return;
      }
      sample(now, partial);
      if (released && entity instanceof CarriedBlock block && block.landing() != null)
        playback.slideTo(center(block.feet(block.landing())), now, visual.inputPosition());
      else
        playback.receive(serverTick, center(update.position()), playbackVelocity(update.velocity()), now);
    }
    if (update.released() && update.complete()) {
      // Vanilla's lerp can still be several steps above the landing point. Finish
      // that lerp before handing rendering back, so the body only lands once.
      if (!entity.isPassenger())
        EntityMotion.snap(entity, update.position(), entity.getYRot(), entity.getXRot(), update.velocity());
      settle(now, partial);
    }
  }

  public void release(CarryReleasePayload release, double now, float partial) {
    if (!matches(release.entityId(), release.entityUuid())
        || release.generation() < generation
        || release.generation() == generation && (released || release.tick() < serverTick)) return;
    startFlight(release.generation(), release.tick(), release.position(), release.velocity(), now, partial);
  }

  private void startFlight(long generation, long tick, Vec3 position, Vec3 velocity, double now, float partial) {
    capture(now, partial);
    CarryBindings.unbindTarget(entity);
    this.generation = generation;
    serverTick = tick;
    released = true;
    ownerId = -1;
    ownerUuid = null;
    hold = null;
    settleCorrection = null;
    playback = new CarryPlayback(tick, center(position), playbackVelocity(velocity), true, now, visual.inputPosition());
    phase = Phase.FLIGHT;
  }

  private Vec3 playbackVelocity(Vec3 velocity) {
    // NoAI mobs retain an impulse but Minecraft skips their travel until AI resumes.
    return entity instanceof Mob mob && mob.isNoAi() ? Vec3.ZERO : velocity;
  }

  public void lostOwner(double now, float partial) {
    ownerId = -1;
    ownerUuid = null;
    suspend(now, partial);
  }

  public void suspend(double now, float partial) {
    if (hold == null && phase != Phase.REMOTE_HOLD) return;
    capture(now, partial);
    settle(now, partial);
  }

  private void settle(double now, float partial) {
    settleCorrection = new CarryPositionCorrection(visual.inputPosition().subtract(actual(partial)), now);
    hold = null;
    playback = null;
    phase = Phase.SETTLING;
  }

  public void tick(double now) {
    if (phase == Phase.SETTLING && settleCorrection.complete(now)) {
      phase = Phase.VANILLA;
      settleCorrection = null;
      visual = null;
    }
  }

  private void capture(double now, float partial) {
    if (phase == Phase.VANILLA) visual = new CarryInterpolation(entity, actual(partial), now);
    else sample(now, partial);
  }

  public Vec3 sample(double now, float partial) {
    if (phase == Phase.VANILLA) return actual(partial);
    if (hold != null || now <= visual.sampledAt()) return visual.position();
    Vec3 point = playback == null ? actual(partial).add(settleCorrection.offset(now)) : playback.sample(now);
    return visual.sample(point, now);
  }

  public AABB bounds(double now) {
    AABB hull = entity.getBoundingBox();
    var model = visual.bounds();
    AABB bounds = hull.minmax(entity instanceof CarriedBlock ? PortalBodyPose.blockBounds(model) : model);
    if (playback != null) bounds = bounds.minmax(hull.move(playback.sample(now).subtract(hull.getCenter())));
    if (settleCorrection != null) bounds = bounds.inflate(settleCorrection.displacement().length());
    return bounds.inflate(.1);
  }

  public boolean hasRetiredFrame() {
    return visual != null && visual.hasRetiredFrame();
  }

  public void teleport(Vec3 position, double now) {
    if (phase == Phase.VANILLA) return;
    var velocity = entity.getDeltaMovement();
    visual = new CarryInterpolation(entity, center(position), now);
    if (hold != null) hold.reset(velocity.scale(1 / GunFireTiming.TICK_SECONDS));
    else if (playback != null)
      playback = new CarryPlayback(serverTick, center(position), playbackVelocity(velocity), released, now, visual.position());
    else {
      phase = Phase.VANILLA;
      settleCorrection = null;
    }
  }

  public void crossed(PortalLink link) {
    if (phase == Phase.VANILLA) return;
    var transform = link.transform();
    visual.rebase(link);
    if (playback != null) playback.transform(transform);
    if (settleCorrection != null) settleCorrection = settleCorrection.transform(transform);
  }

  private boolean matches(int id, UUID uuid) {
    return entity.getId() == id && entity.getUUID().equals(uuid);
  }

  private Vec3 center(Vec3 position) {
    return position.add(0, entity.getBbHeight() * .5, 0);
  }

  private Vec3 actual(float partial) {
    return center(MinecraftEntityMotion.feet(entity, partial));
  }
}
