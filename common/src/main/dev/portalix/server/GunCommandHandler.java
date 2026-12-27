package dev.portalix.server;

import dev.portalix.PortalixMod;
import dev.portalix.api.PortalColor;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunMoisture;
import dev.portalix.gun.GunMuzzle;
import dev.portalix.gun.GunPermissions;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.placement.BlockPortalPlacement;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.server.carry.CarryController;
import dev.portalix.server.portal.GunPortalRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class GunCommandHandler {
  private static final int DENIAL_INTERVAL_TICKS = 40;
  private final Map<UUID, Long> lastAcceptedCommandTick = new HashMap<>();
  private final Map<UUID, Long> lastGrabTick = new HashMap<>();
  private final Map<UUID, Long> lastDenialTick = new HashMap<>();
  private final PortalShotManager shots;
  private final GunStateSync stateSync;

  private final CarryController carryController;
  private final GunPortalRegistry portalRegistry;
  private final GunStateBroadcaster broadcaster;
  private final GunAccess access;

  GunCommandHandler(
      CarryController carryController,
      GunPortalRegistry portalRegistry,
      PortalShotManager shots,
      GunStateBroadcaster broadcaster,
      GunStateSync stateSync,
      GunAccess access) {
    this.carryController = carryController;
    this.portalRegistry = portalRegistry;
    this.broadcaster = broadcaster;
    this.shots = shots;
    this.stateSync = stateSync;
    this.access = access;
  }

  void updateMoisture(ServerPlayer player) {
    if (!PortalixMod.isHoldingPortalix(player)) return;
    var stack = player.getMainHandItem();
    var muzzle = GunMuzzle.position(player, PortalEyePose.sample(player));
    var level = ServerLevels.of(player);
    if (GunMoisture.update(stack, BlockPortalPlacement.inWater(level, muzzle), level.getGameTime())
        && GunPermissions.canUse(player) && access.allows(player)) {
      reset(player, PortalGunIdentity.ensure(stack), true);
    }
  }

  void receiveCommand(ServerPlayer player, GunCommand command) {
    carryController.checkEquipment(player);
    if (command == GunCommand.SYNC_STATE) {
      stateSync.requestSync(player);
      return;
    }
    if (!GunPermissions.canUse(player)) return;
    long tick = ServerLevels.of(player).getServer().getTickCount();
    UUID owner = player.getUUID();
    if (!access.allows(player)) {
      Long previousDenial = lastDenialTick.get(owner);
      if (previousDenial == null || tick - previousDenial >= DENIAL_INTERVAL_TICKS) {
        lastDenialTick.put(owner, tick);
        player.sendSystemMessage(Component.translatable("message.portalix.access.denied"), true);
      }
      return;
    }
    if (command.resetting()
        && EntityPortalState.of(player).crossedWithin(GunFireTiming.RESET_CROSSING_COOLDOWN_NANOS))
      return;
    Map<UUID, Long> cooldown =
        command == GunCommand.TOGGLE_GRAB ? lastGrabTick : lastAcceptedCommandTick;
    boolean immediate = command == GunCommand.RELEASE || command.resetting();
    if (!immediate) {
      Long previous = cooldown.get(owner);
      if (previous != null && tick - previous < GunFireTiming.ACTION_COOLDOWN_TICKS) {
        // Commands spaced apart on the client can reach the server together.
        if (carryController.isHolding(owner)) broadcaster.sendSnapshot(player, player);
        return;
      }
      cooldown.put(owner, tick);
    }
    if (!immediate) updateMoisture(player);
    var stack = player.getMainHandItem();
    long since = GunMoisture.dryingSince(stack);
    if (GunMoisture.blocked(since, ServerLevels.of(player).getGameTime())) {
      if (command.firing()) broadcaster.sendEvent(player,
          GunEventKind.fire(command == GunCommand.FIRE_ORANGE));
      else if (command == GunCommand.TOGGLE_GRAB && since != GunMoisture.SUBMERGED)
        broadcaster.sendEvent(player, GunEventKind.GRAB_FAILED);
      return;
    }
    switch (command) {
      case TOGGLE_GRAB -> carryController.toggleGrab(player);
      case RELEASE -> carryController.requestRelease(player, false);
      case RESET -> reset(player, PortalGunIdentity.ensure(stack), false);
      case RESET_BLUE, RESET_ORANGE -> {
        UUID gun = PortalGunIdentity.get(stack);
        var color = command == GunCommand.RESET_BLUE ? PortalColor.BLUE : PortalColor.ORANGE;
        if (gun != null && portalRegistry.close(gun, color)) {
          shots.cancel(gun, color);
          broadcaster.sendEvent(player, GunEventKind.PORTAL_CLOSED);
        } else stateSync.requestSync(player);
      }
      case FIRE_BLUE, FIRE_ORANGE -> {
        if (carryController.isHolding(owner))
          carryController.requestRelease(player, command == GunCommand.FIRE_BLUE);
        else {
          if (since != GunMoisture.DRY) GunMoisture.clear(stack);
          shots.fire(player, command == GunCommand.FIRE_ORANGE);
        }
      }
    }
  }

  private void reset(ServerPlayer player, UUID gun, boolean submerged) {
    boolean cancelled = shots.cancel(gun);
    boolean released = submerged
        ? carryController.dropForReset(player) : carryController.requestRelease(player, false);
    boolean closed = portalRegistry.clear(gun);
    if (cancelled || released || closed) {
      var event = GunEventKind.RESET;
      if (submerged) event = released ? GunEventKind.WATER_RESET_WITH_RELEASE : GunEventKind.WATER_RESET;
      broadcaster.sendEvent(player, event);
    } else if (!submerged) stateSync.requestSync(player);
  }

  void disconnect(ServerPlayer player) {
    this.lastAcceptedCommandTick.remove(player.getUUID());
    this.lastGrabTick.remove(player.getUUID());
    this.lastDenialTick.remove(player.getUUID());
  }

  void clear() {
    this.lastAcceptedCommandTick.clear();
    this.lastGrabTick.clear();
    this.lastDenialTick.clear();
  }
}
