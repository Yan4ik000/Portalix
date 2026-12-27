package dev.portalix.server;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunMuzzle;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.PortalImpactPayload;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.placement.BlockPortalPlacement;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.server.portal.GunPortalRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class PortalShotManager {
  private final GunPortalRegistry portalRegistry;
  private final GunStateBroadcaster broadcaster;
  private final GunAccess access;
  private final List<PendingShot> pendingShots = new ArrayList<>();
  private final Map<UUID, Long> revokedThrough = new HashMap<>();
  private long shotSequence;

  private record PendingShot(
      long targetTick,
      UUID owner,
      UUID gun,
      ServerLevel level,
      PortalColor color,
      float yaw,
      BlockHitResult hit,
      GunShotPayload shot,
      Set<UUID> audience,
      double range) {}

  PortalShotManager(GunPortalRegistry portalRegistry, GunStateBroadcaster broadcaster, GunAccess access) {
    this.portalRegistry = portalRegistry;
    this.broadcaster = broadcaster;
    this.access = access;
  }

  void synchronize(ServerPlayer observer, boolean force) {
    for (var pending : pendingShots) {
      if (!revoked(pending)
          && ServerLevels.of(observer) == pending.level
          && (observes(observer, pending.shot.start(), pending.range * pending.range)
              || observes(observer, pending.shot.end(), pending.range * pending.range))
          && ModNetworking.canPlayerReceive(observer, GunShotPayload.TYPE)) {
        if (pending.audience.add(observer.getUUID()) || force)
          ModNetworking.sendToPlayer(observer, pending.shot);
      }
    }
  }

  private static boolean observes(ServerPlayer observer, Vec3 position, double squaredRange) {
    if (observer.distanceToSqr(position) <= squaredRange) return true;
    return PlayerPortalVisibility.of(observer).eyes().stream()
        .anyMatch(eye -> eye.distanceToSqr(position) <= squaredRange);
  }

  void fire(ServerPlayer player, boolean orange) {
    ServerLevel level = ServerLevels.of(player);
    MinecraftServer server = level.getServer();
    int viewDistance =
        player.requestedViewDistance() > 0
            ? player.requestedViewDistance()
            : server.getPlayerList().getViewDistance();
    double maxRange = viewDistance * 16.0 * 0.9;

    var pose = PortalEyePose.sample(player);
    Vec3 eye = pose.position();
    Vec3 look = pose.forward();
    Vec3 end = eye.add(look.scale(maxRange));
    Vec3 muzzle = GunMuzzle.position(player, pose);
    var trace = BlockPortalPlacement.trace(player, eye, muzzle, end);
    BlockHitResult hit = trace.hit();
    PortalColor color = orange ? PortalColor.ORANGE : PortalColor.BLUE;

    Vec3 impactPos = hit.getLocation();
    int travelTicks = GunFireTiming.shotTravelTicks(muzzle.distanceTo(impactPos));

    long sequence = ++this.shotSequence;

    broadcaster.sendEvent(player, GunEventKind.fire(orange));

    GunShotPayload shot =
        new GunShotPayload(
            player.getId(),
            muzzle,
            impactPos,
            trace.kind(),
            orange,
            trace.kind() == GunShotPayload.End.WATER ? impactPos.subtract(muzzle).normalize() : look,
            level.getGameTime(),
            travelTicks,
            sequence,
            PortalGunVariant.of(player.getMainHandItem()));

    double trackingRangeSqr = maxRange * maxRange;
    Set<UUID> audience = new HashSet<>();
    for (ServerPlayer other : level.players()) {
      if ((observes(other, muzzle, trackingRangeSqr)
              || observes(other, impactPos, trackingRangeSqr))
          && ModNetworking.canPlayerReceive(other, GunShotPayload.TYPE)) {
        ModNetworking.sendToPlayer(other, shot);
        audience.add(other.getUUID());
      }
    }
    this.pendingShots.add(
        new PendingShot(
            server.getTickCount() + travelTicks,
            player.getUUID(),
            PortalGunIdentity.ensure(player.getMainHandItem()),
            level,
            color,
            player.getYRot(),
            hit,
            shot,
            audience,
            maxRange));
  }

  void tick(MinecraftServer server) {
    long now = server.getTickCount();
    var iterator = pendingShots.iterator();
    while (iterator.hasNext()) {
      PendingShot pending = iterator.next();
      ServerPlayer player = server.getPlayerList().getPlayer(pending.owner);
      if (player == null
          || !player.isAlive()
          || player.isSpectator()
          || ServerLevels.of(player) != pending.level
          || !canResolve(player, pending)) {
        iterator.remove();
        continue;
      }
      if (now < pending.targetTick) continue;
      iterator.remove();
      if (pending.shot.endKind() != GunShotPayload.End.BLOCK) continue;
      impact(player, pending);
    }
  }

  private void impact(ServerPlayer player, PendingShot pending) {
    var placement =
        BlockPortalPlacement.find(
            player,
            pending.hit,
            pending.yaw,
            portalRegistry.obstacles(
                pending.gun, pending.color, pending.level.dimension(), pending.hit.getLocation()));
    boolean placed =
        placement.isPresent()
            && portalRegistry.apply(
                player, pending.gun, pending.color, placement.get(), pending.shot.variant(),
                () -> canResolve(player, pending));
    PortalImpactPayload impact =
        new PortalImpactPayload(
            pending.shot.sequence(),
            pending.shot.start(),
            placement.map(PortalEndpoint::center).orElse(pending.hit.getLocation()),
            placement.map(PortalEndpoint::normal)
                .orElseGet(() -> PortalSurface.vector(pending.hit.getDirection())),
            pending.color == PortalColor.ORANGE,
            placed,
            pending.level.getGameTime(),
            pending.shot.variant());
    for (ServerPlayer observer : pending.level.players()) {
      if ((pending.audience.contains(observer.getUUID())
              || observes(observer, impact.position(), pending.range * pending.range))
          && ModNetworking.canPlayerReceive(observer, PortalImpactPayload.TYPE)) {
        ModNetworking.sendToPlayer(observer, impact);
      }
    }
  }

  boolean cancel(UUID gun) {
    return pendingShots.removeIf(shot -> shot.gun.equals(gun));
  }

  void cancel(UUID gun, PortalColor color) {
    pendingShots.removeIf(shot -> shot.gun.equals(gun) && shot.color == color);
  }

  void revoke(UUID owner) {
    revokedThrough.put(owner, shotSequence);
  }

  private boolean revoked(PendingShot pending) {
    return pending.shot.sequence() <= revokedThrough.getOrDefault(pending.owner, 0L);
  }

  private boolean canResolve(ServerPlayer player, PendingShot pending) {
    return !revoked(pending) && access.allows(player);
  }

  void disconnect(UUID player) {
    pendingShots.removeIf(shot -> shot.owner.equals(player));
    for (var shot : pendingShots) shot.audience.remove(player);
    revokedThrough.remove(player);
  }

  void clear() {
    pendingShots.clear();
    revokedThrough.clear();
  }
}
