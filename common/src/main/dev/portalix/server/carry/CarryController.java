package dev.portalix.server.carry;

import dev.portalix.PortalixMod;
import dev.portalix.api.CarryPermission;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.carry.CarryFollowMotion;
import dev.portalix.carry.EntityCarryWorld;
import dev.portalix.compat.minecraft.CarriedEntityMotion;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.compat.minecraft.InventoryAccess;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunPermissions;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.carry.CarryGrabPayload;
import dev.portalix.network.carry.CarryStatePayload;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.network.gun.GunStatePayload;
import dev.portalix.platform.PortalPlatform;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalCrossingSync;
import dev.portalix.server.EntityObservers;
import dev.portalix.server.GunStateBroadcaster;
import dev.portalix.server.PortalServerEvents;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CarryController {
  private static final double RANGE = 2.0;
  private static final double THROW_SPEED = 0.625;
  private static final int MIN_RELEASE_PICKUP_DELAY_TICKS = 10;

  private static final TagKey<EntityType<?>> CARRYABLE =
      TagKey.create(Registries.ENTITY_TYPE, PortalixMod.id("carryable"));

  private static final TagKey<EntityType<?>> CARRY_BLACKLIST =
      TagKey.create(Registries.ENTITY_TYPE, PortalixMod.id("carry_blacklist"));
  private static final UUID ZERO_UUID = GunStatePayload.EMPTY_TARGET;

  private final GunStateBroadcaster broadcaster;
  private final Predicate<ServerPlayer> gunAllowed;

  public CarryController(GunStateBroadcaster broadcaster, Predicate<ServerPlayer> gunAllowed) {
    this.broadcaster = broadcaster;
    this.gunAllowed = gunAllowed;
  }

  private final Map<UUID, Hold> heldByOwner = new HashMap<>();
  private final Map<UUID, Flight> flights = new HashMap<>();
  private final Map<UUID, Hold> heldByEntity = new HashMap<>();
  private long generation;
  // Session-local carry state counter incremented once per server tick (not level gameTime).
  private long carryTick;

  public int targetId(UUID owner) {
    Hold hold = this.heldByOwner.get(owner);
    return hold == null ? -1 : hold.entity.getId();
  }

  public UUID targetUuid(UUID owner) {
    Hold hold = this.heldByOwner.get(owner);
    return hold == null ? ZERO_UUID : hold.entity.getUUID();
  }

  public int holdTicks(UUID owner) {
    Hold hold = this.heldByOwner.get(owner);
    return hold == null ? 0 : hold.age;
  }

  public boolean isHolding(UUID owner) {
    return this.heldByOwner.containsKey(owner);
  }

  private boolean isCarried(Entity entity) {
    return this.heldByEntity.containsKey(entity.getUUID());
  }

  public boolean inFlight(Entity entity) {
    var flight = flights.get(entity.getUUID());
    return flight != null && flight.entity == entity;
  }

  private static boolean canCarry(Entity entity) {
    return entity.isAlive()
        && !entity.isPassenger()
        && !entity.isVehicle()
        && !entity.getType().builtInRegistryHolder().is(CARRY_BLACKLIST)
        && (entity instanceof CarriedBlock block ? block.canTakeOver()
            : entity.getType().builtInRegistryHolder().is(CARRYABLE));
  }

  public void toggleGrab(ServerPlayer player) {
    if (isHolding(player.getUUID())) {
      requestRelease(player, false);
      return;
    }
    if (!GunPermissions.canCarry(player) || !gunAllowed.test(player)) {
      broadcaster.sendEvent(player, GunEventKind.GRAB_FAILED);
      return;
    }
    GrabSelection selection = resolveGrabTarget(player);
    if (selection == null) {
      broadcaster.sendEvent(player, GunEventKind.GRAB_FAILED);
      return;
    }
    beginHold(player, selection);
  }

  private record GrabSelection(Entity target, List<PortalLinkId> route, List<PortalLink> resolved) {}

  private @Nullable GrabSelection resolveGrabTarget(ServerPlayer player) {
    var eye = PortalEyePose.sample(player);
    var ray =
        PortalRaycast.cast(
            player,
            eye.position(),
            eye.forward().scale(RANGE),
            entity -> canCarry(entity) && !isCarried(entity),
            Block.OUTLINE,
            Fluid.NONE,
            .1);
    Entity target = switch (ray.hit()) {
      case EntityHitResult hit -> hit.getEntity();
      case BlockHitResult hit when hit.getType() == HitResult.Type.BLOCK ->
          CarriedBlock.prepare(player, hit.getBlockPos());
      default -> null;
    };
    if (target == null) return null;
    var level = ServerLevels.of(player);
    var topology = PortalTopology.links(level);
    var ownerPosition = player.position();
    var targetPosition = target.position();
    var targetBounds = target.getBoundingBox();
    var gun = player.getMainHandItem();
    int slot = InventoryAccess.selectedSlot(player);
    var references = new ArrayList<PortalLinkId>();
    for (var link : eye.eyePath()) references.add(PortalLinkId.fromLink(link));
    references.addAll(ray.links().stream().map(PortalLinkId::fromLink).toList());
    var route = PortalRoutes.simplifyIds(references);
    var resolved = CarryAnchor.resolveRoute(player, route);
    if (resolved == null) return null;

    // Re-validate entity, position, equipment, and portal topology after permission callbacks.
    BooleanSupplier permitted = () ->
        CarryPermission.EVENT.invoker().allow(player, target, CarryPermission.Operation.GRAB, targetPosition)
            && player.level() == level && level.getEntity(player.getId()) == player
            && target.level() == level && target.isAlive()
            && player.position().equals(ownerPosition) && target.getBoundingBox().equals(targetBounds)
            && PortalTopology.links(level) == topology
            && GunPermissions.canCarry(player) && gunAllowed.test(player) && player.getMainHandItem() == gun
            && InventoryAccess.selectedSlot(player) == slot
            && !isHolding(player.getUUID()) && !isCarried(target);
    if (ray.hit() instanceof BlockHitResult && target instanceof CarriedBlock block) {
      if (!lift(player, block, permitted)) return null;
    } else {
      if (!permitted.getAsBoolean() || level.getEntity(target.getId()) != target || !canCarry(target)) return null;
      if (target instanceof CarriedBlock block) block.takeOver(player);
    }
    return new GrabSelection(target, route, resolved);
  }

  private static boolean lift(ServerPlayer player, CarriedBlock block, BooleanSupplier permitted) {
    var level = ServerLevels.of(player);
    var canceled = new ArrayList<Runnable>(block.parts());
    for (int i = 0; i < block.parts(); i++) {
      var pos = block.originCell(i);
      var state = block.state(i);
      var entity = level.getBlockEntity(pos);
      // A veto on the second half also cancels the first, with its original inventory.
      canceled.add(() -> PortalPlatform.INSTANCE.canceledBlockBreak(level, player, pos, state, entity));
      if (!PortalPlatform.INSTANCE.beforeBlockBreak(level, player, pos, state)) {
        canceled.forEach(Runnable::run);
        return false;
      }
    }
    if (permitted.getAsBoolean() && block.lift(player)) return true;
    canceled.forEach(Runnable::run);
    return false;
  }

  private void beginHold(ServerPlayer player, GrabSelection selection) {
    Entity target = selection.target();
    var level = player.level();
    flights.remove(target.getUUID());
    Hold hold = new Hold(target, player, ++generation, carryTick, selection.resolved());
    heldByOwner.put(player.getUUID(), hold);
    heldByEntity.put(target.getUUID(), hold);
    CarryBindings.bind(
        level, player.getId(), target.getId(), player.getUUID(), target.getUUID(), selection.route());
    CarriedEntityMotion.grab(target);

    broadcaster.sendGrab(target, player, grabSnapshot(hold));
    broadcaster.sendEvent(player, GunEventKind.GRABBED);
  }

  public boolean requestRelease(ServerPlayer player, boolean launch) {
    Hold hold = heldByOwner.get(player.getUUID());
    if (hold == null) return false;
    Release next = launch ? Release.THROW : Release.DROP;
    if (hold.release == next) return false;
    hold.release = next;
    return true;
  }

  public void checkEquipment(ServerPlayer player) {
    var hold = heldByOwner.get(player.getUUID());
    if (hold != null && !hold.hasEquippedGun(player))
      drop(player.getUUID(), player);
  }

  private boolean holdValid(ServerPlayer player, Hold hold) {
    Entity entity = hold.entity;
    return heldByOwner.get(hold.owner) == hold
        && heldByEntity.get(entity.getUUID()) == hold
        && hold.hasEquippedGun(player)
        && gunAllowed.test(player)
        && entity.level() == hold.level
        && player.level() == hold.level
        && hold.level.getEntity(entity.getId()) == entity
        && hold.level.getEntity(player.getId()) == player
        && entity.isAlive()
        && !entity.isPassenger()
        && !entity.isVehicle()
        && CarryBindings.holderId(entity) == hold.ownerId;
  }

  public void tick(MinecraftServer server) {
    carryTick++;
    tickFlights();
    if (heldByOwner.isEmpty()) return;
    for (Hold hold : List.copyOf(heldByOwner.values())) {
      if (heldByOwner.get(hold.owner) == hold) tickHold(server, hold);
    }
  }

  private void tickFlights() {
    var iterator = flights.values().iterator();
    while (iterator.hasNext()) {
      Flight flight = iterator.next();
      Entity entity = flight.entity;
      if (entity.isRemoved() || entity.level().getEntity(entity.getId()) != entity) {
        iterator.remove();
        continue;
      }
      boolean complete = flight.complete();
      broadcaster.sendCarryState(entity, null, flightSnapshot(flight, complete));
      if (complete) iterator.remove();
      else flight.recordPosition();
    }
  }

  private void tickHold(MinecraftServer server, Hold hold) {
    ServerPlayer player = server.getPlayerList().getPlayer(hold.owner);
    Entity entity = hold.entity;
    if (!holdValid(player, hold)) {
      finishRelease(hold, player, false);
      return;
    }
    var target = CarryAnchor.holdTarget(player);
    var previous = CarryBindings.route(entity);
    var resolved = CarryAnchor.resolveRoute(entity, previous);
    var route = resolved == null ? null : target.reachableRoute(player, entity, resolved);
    if (route == null) {
      finishRelease(hold, player, false);
      return;
    }
    ++hold.age;
    if (entity instanceof CarriedBlock block) block.followYaw(player.getYRot());
    if (!route.equals(resolved)) {
      if (!CarryBindings.reconnect(entity, previous, route)) return;
      // Only the path from the gun changes. The body stays in its current frame.
      if (!(entity instanceof CarriedBlock))
        hold.yawOffset += CarryAnchor.routeYaw(player, resolved) - CarryAnchor.routeYaw(player, route);
      hold.motion.reset(hold.stepVelocity.scale(1 / GunFireTiming.TICK_SECONDS));
      broadcaster.sendGrab(entity, player, grabSnapshot(hold));
    }
    if (hold.release == Release.THROW) {
      var topology = PortalTopology.links(hold.level);
      var ownerPosition = player.position();
      var targetPosition = entity.position();
      var references = CarryBindings.route(entity);
      boolean allowed = CarryPermission.EVENT.invoker()
          .allow(player, entity, CarryPermission.Operation.THROW, targetPosition);
      if (!holdValid(player, hold)
          || PortalTopology.links(hold.level) != topology
          || !player.position().equals(ownerPosition) || !entity.position().equals(targetPosition)
          || !CarryBindings.route(entity).equals(references)) {
        finishRelease(hold, player, false);
        return;
      }
      if (!allowed && hold.release == Release.THROW) {
        hold.release = null;
        broadcaster.sendEvent(player, GunEventKind.GRAB_FAILED);
      }
    }
    if (hold.release != null) {
      finishRelease(hold, player, hold.release == Release.THROW);
      return;
    }
    var hull = entity.getBoundingBox();
    var desired = target.goal(entity, route, hull);
    var movement = hold.motion.step(hold.collisions, hull.getCenter(),
        desired, GunFireTiming.TICK_SECONDS);
    var completed = CarryMovement.apply(player, entity, movement,
        () -> hold.release == null && holdValid(player, hold));
    if (heldByOwner.get(hold.owner) != hold) return;
    route = hold.release == null && holdValid(player, hold) ? CarryBindings.resolve(entity) : null;
    if (completed == null || route == null) {
      hold.stepVelocity = Vec3.ZERO;
      finishRelease(hold, player, false);
      return;
    }
    hold.stepVelocity = completed.movement();
    if (completed != movement)
      hold.motion.reset(hold.stepVelocity.scale(1 / GunFireTiming.TICK_SECONDS));
    float yaw = entity.getYRot();
    if (!(entity instanceof CarriedBlock)) yaw = CarryAnchor.routeYaw(player, route) + hold.yawOffset;
    if (entity instanceof CarriedBlock block) block.applyBlockEffects();
    CarriedEntityMotion.hold(entity, yaw);
    hold.simulationTick = carryTick;
    broadcaster.sendCarryState(
        entity,
        player,
        new CarryStatePayload(
            entity.getId(),
            entity.getUUID(),
            hold.generation,
            hold.simulationTick,
            entity.position(),
            hold.stepVelocity,
            false,
            false));
  }

  public void drop(UUID owner, ServerPlayer player) {
    Hold hold = heldByOwner.get(owner);
    if (hold != null) finishRelease(hold, player, false);
  }

  private void finishRelease(Hold hold, ServerPlayer player, boolean launch) {
    var event = detach(hold, player, launch);
    if (player != null && event != null) broadcaster.sendEvent(player, event);
  }

  public boolean dropForReset(ServerPlayer player) {
    Hold hold = heldByOwner.get(player.getUUID());
    return hold != null && detach(hold, player, false) != null;
  }

  private @Nullable GunEventKind detach(Hold hold, ServerPlayer player, boolean launch) {
    if (!heldByOwner.remove(hold.owner, hold)) return null;
    Entity entity = hold.entity;
    if (!hold.hasEquippedGun(player) || player.level() != hold.level || entity.level() != hold.level) {
      launch = false;
      hold.stepVelocity = Vec3.ZERO;
    } else if (carryTick > hold.simulationTick + 1) hold.stepVelocity = Vec3.ZERO;
    this.heldByEntity.remove(entity.getUUID(), hold);
    var releaseRoute = CarryBindings.resolve(entity);
    launch &= releaseRoute != null;
    CarryBindings.unbindOwner(hold.level, hold.ownerId);
    CarriedEntityMotion.release(entity, MIN_RELEASE_PICKUP_DELAY_TICKS);

    entity.setDeltaMovement(
        launch
            ? CarryAnchor.routeLookDirection(player, releaseRoute)
                .scale(THROW_SPEED)
                .add(hold.stepVelocity)
            : hold.stepVelocity);
    EntityMotion.syncVelocity(entity);
    flights.put(entity.getUUID(), new Flight(entity, hold.generation));
    broadcaster.sendRelease(
        entity, player, launch, hold.generation, carryTick);
    return launch ? GunEventKind.THROWN : GunEventKind.RELEASED;
  }

  public void portalsClosing(ServerLevel level, List<PortalLink> links) {
    var retired = new HashSet<PortalLinkId>();
    for (var link : links) {
      retired.add(PortalLinkId.fromLink(link));
      retired.add(PortalLinkId.fromLink(link.inverse()));
    }
    var owners = new ArrayList<UUID>();
    for (var entry : heldByOwner.entrySet()) {
      Hold hold = entry.getValue();
      if (hold.level == level
          && CarryBindings.route(hold.entity).stream().anyMatch(retired::contains))
        owners.add(entry.getKey());
    }
    for (UUID owner : owners)
      drop(owner, level.getServer().getPlayerList().getPlayer(owner));
  }

  public void clear() {
    for (UUID id : new ArrayList<>(this.heldByOwner.keySet())) {
      drop(id, null);
    }
    this.heldByEntity.clear();
    this.flights.clear();
  }

  public void trackingStarted(Entity entity, ServerPlayer observer) {
    Hold hold = heldByEntity.get(entity.getUUID());
    if (hold != null && hold.entity == entity) {
      synchronizeHold(hold, observer);
      return;
    }
    Flight flight = flights.get(entity.getUUID());
    if (flight != null && flight.entity == entity
        && ModNetworking.canPlayerReceive(observer, CarryStatePayload.TYPE))
      PortalCrossingSync.sendAfterCrossing(entity, observer, flightSnapshot(flight, false));
    Hold owned = heldByOwner.get(entity.getUUID());
    if (owned != null && owned.ownerId == entity.getId() && owned.level == entity.level()
        && EntityObservers.tracking(owned.entity).contains(observer))
      synchronizeHold(owned, observer);
  }

  public void synchronize(ServerPlayer observer) {
    for (var entry : heldByOwner.entrySet()) {
      var hold = entry.getValue();
      if (hold.entity.level() == observer.level()
          && (entry.getKey().equals(observer.getUUID())
              || EntityObservers.tracking(hold.entity).contains(observer)))
        synchronizeHold(hold, observer);
    }
    for (var flight : flights.values()) {
      if (flight.entity.level() == observer.level()
          && EntityObservers.tracking(flight.entity).contains(observer)
          && ModNetworking.canPlayerReceive(observer, CarryStatePayload.TYPE))
        PortalCrossingSync.sendAfterCrossing(
            flight.entity, observer, flightSnapshot(flight, false));
    }
  }

  private static void synchronizeHold(Hold hold, ServerPlayer observer) {
    if (!ModNetworking.canPlayerReceive(observer, CarryGrabPayload.TYPE)) return;
    PortalServerEvents.observePortals(observer, CarryBindings.route(hold.entity));
    PortalCrossingSync.sendAfterCrossing(hold.entity, observer, grabSnapshot(hold));
  }

  private CarryStatePayload flightSnapshot(Flight flight, boolean complete) {
    Entity entity = flight.entity;
    return new CarryStatePayload(
        entity.getId(),
        entity.getUUID(),
        flight.generation,
        carryTick,
        entity.position(),
        entity.getDeltaMovement(),
        true,
        complete);
  }

  private static CarryGrabPayload grabSnapshot(Hold hold) {
    return new CarryGrabPayload(
        hold.entity.getId(),
        hold.entity.getUUID(),
        hold.generation,
        hold.ownerId,
        hold.owner,
        hold.simulationTick,
        hold.entity.position(),
        hold.stepVelocity,
        CarryBindings.route(hold.entity));
  }

  private static final class Flight {
    final Entity entity;
    final long generation;
    Vec3 position;
    long crossing;

    Flight(Entity entity, long generation) {
      this.entity = entity;
      this.generation = generation;
      recordPosition();
    }

    void recordPosition() {
      position = entity.position();
      crossing = EntityPortalState.of(entity).crossingSequence();
    }

    boolean complete() {
      if (entity instanceof CarriedBlock block)
        return block.onGround() && block.landing() == null && block.getDeltaMovement().lengthSqr() == 0;
      if (entity.isPassenger() || EntityMotion.minecartOnRails(entity) != null) return true;
      if (entity instanceof Mob mob) {
        // A mob can keep walking after impact. NoAI mobs never travel despite retaining the impulse.
        if (mob.onGround() || mob.isNoAi() || mob.hasLandedInLiquid() || mob.onClimbable() || mob.isNoGravity())
          return true;
        // A hovering or climbing flyer has taken over from gravity. A portal can also turn a fall upwards.
        if (mob.getY() <= position.y && mob.getDeltaMovement().y >= 0
            && EntityPortalState.of(mob).crossingSequence() == crossing) return true;
      }
      return entity.onGround() && !entity.isAlive()
          || entity.position().distanceToSqr(position) < 1.0E-10
              && (entity.onGround() || entity.getDeltaMovement().lengthSqr() < 1.0E-10);
    }
  }

  private enum Release {
    DROP,
    THROW
  }

  private static final class Hold {
    final Entity entity;
    final EntityCarryWorld collisions;
    final CarryFollowMotion motion;
    final long generation;
    final Level level;
    float yawOffset;
    final int ownerId;
    final UUID owner;
    final UUID gun;
    final Item gunItem;
    final int gunSlot;
    // Current per-tick displacement (blocks/tick), reused as initial velocity on release.
    Vec3 stepVelocity;
    int age;
    Release release;
    long simulationTick;

    Hold(Entity entity, ServerPlayer player, long generation, long carryTick, List<PortalLink> route) {
      this.generation = generation;
      this.simulationTick = carryTick;
      this.ownerId = player.getId();
      this.owner = player.getUUID();
      var stack = player.getMainHandItem();
      this.gun = PortalGunIdentity.ensure(stack);
      this.gunItem = stack.getItem();
      this.gunSlot = InventoryAccess.selectedSlot(player);
      this.entity = entity;
      this.collisions = new EntityCarryWorld(entity);
      this.motion = new CarryFollowMotion(
          entity.getDeltaMovement().scale(1 / GunFireTiming.TICK_SECONDS));
      this.level = entity.level();
      this.stepVelocity = entity.getDeltaMovement();
      if (entity instanceof CarriedBlock block) block.beginTurnTracking(player.getYRot());
      else this.yawOffset = entity.getYRot() - CarryAnchor.routeYaw(player, route);
    }

    boolean hasEquippedGun(ServerPlayer player) {
      return GunPermissions.canCarry(player)
          && player.getId() == ownerId
          && InventoryAccess.selectedSlot(player) == gunSlot
          && player.getMainHandItem().is(gunItem)
          && gun.equals(PortalGunIdentity.get(player.getMainHandItem()));
    }
  }
}
