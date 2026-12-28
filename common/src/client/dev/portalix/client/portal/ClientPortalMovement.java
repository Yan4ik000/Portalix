package dev.portalix.client.portal;

import dev.portalix.carry.CarryBindings;
import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.client.portal.scene.PortalViewHorizon;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.network.portal.EntityPortalCrossingPayload;
import dev.portalix.network.portal.EntityPortalDataPayload;
import dev.portalix.network.portal.EntityPortalInitPayload;
import dev.portalix.network.portal.PlayerPortalMoveAckPayload;
import dev.portalix.network.portal.PlayerPortalMovePayload;
import dev.portalix.network.portal.PortalPositionCorrectionPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalCrossingSync;
import dev.portalix.portal.traversal.PortalEntityInitialization;
import dev.portalix.portal.traversal.PortalEntityMovement;
import dev.portalix.portal.traversal.PortalItemRotation;
import dev.portalix.portal.traversal.PortalMotionHistory;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.portal.traversal.ProjectilePortalMovement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import org.jspecify.annotations.Nullable;

public final class ClientPortalMovement {
  private static long sequence;
  private static long acknowledged;
  private static @Nullable PortalPositionCorrectionPayload positionCorrection;
  private static final List<PortalEntityMovement.Crossing> pendingCrossings = new ArrayList<>();
  private static final List<PlayerPortalMovePayload> pendingMoves = new ArrayList<>();
  private static final PlayerPortalMoves ownerMoves = new PlayerPortalMoves();

  private ClientPortalMovement() {}

  public static void register(ClientNetworking.Registration registration) {
    ClientProjectileMovement.register(registration);
    registration.register(PortalPositionCorrectionPayload.TYPE, (packet, context) -> positionCorrection = packet);
    PortalMovementPackets.registerEntityCorrection(registration);
    registration.register(EntityPortalDataPayload.TYPE, (packet, context) -> {
      var entity = context.level == null ? null : context.level.getEntity(packet.entityId());
      if (entity == null || !entity.getUUID().equals(packet.entityUuid())) return;
      switch (packet.state()) {
        case EntityPortalDataPayload.PlayerPose pose -> {
          if (entity instanceof Player player && PortalPassagePose.acceptNetworkScale(player, pose.scale()))
            PortalPassagePose.set(player, pose.scale());
        }
        case EntityPortalDataPayload.ItemRotation rotation -> {
          if (entity instanceof ItemEntity item)
            ((PortalItemRotation.Access) item).portalix$rotation(rotation.rotation());
        }
      }
    });
    registration.register(EntityPortalInitPayload.TYPE, (packet, context) -> {
      var level = context.level;
      var entity = level == null ? null : level.getEntity(packet.entityId());
      if (entity == null || !entity.getUUID().equals(packet.entityUuid())) return;
      List<PortalLink> ownerRoute = List.of();
      if (entity instanceof FishingHook hook && packet.state() instanceof EntityPortalInitPayload.FishingTether tether) {
        var owner = hook.getPlayerOwner();
        if (owner != null && owner == Minecraft.getInstance().player
            && (!owner.isPassenger() || owner.getRootVehicle().getControllingPassenger() == owner))
          ownerRoute = ownerMoves.ownerRoute(tether.completedOwnerMove(), tether.activeOwnerCrossings());
        else if (owner != null) {
          var remote = RemotePortalInterpolation.of(owner);
          if (remote != null) ownerRoute = remote.pendingCrossings().stream()
              .map(PortalEntityMovement.Crossing::link).toList();
        }
      }
      PortalEntityInitialization.apply(entity, packet, ownerRoute);
    });
    PortalCrossingSync.setClientListeners(
        (entity, event) -> {
          // A predicted body turns when its visible center crosses. The packet
          // can arrive after it has already crossed back.
          if (!PortalixClient.carryController().predicted(entity)) PortalBodyPose.crossed(entity, event.link());
          if (entity != Minecraft.getInstance().player) return;
          PortalCameraController.bodyCrossed(
              event.eventId(),
              event.link(),
              event.beforeYaw(),
              event.beforePitch());
          var player = Minecraft.getInstance().player;
          if (!player.isPassenger() || player.getRootVehicle().getControllingPassenger() == player)
            pendingCrossings.add(event);
        },
        (entity, result) -> {
          var player = Minecraft.getInstance().player;
          if (player == null || !PortalEntityMovement.clientPredicted(
              entity, result.mover(), result.requested(), result.beforeVelocity())
              || entity != player
                  && (entity != player.getRootVehicle()
                      || entity.getControllingPassenger() != player)) return;
          var first = result.crossings().isEmpty() ? null : result.crossings().getFirst();
          var rider = pendingCrossings.isEmpty() ? null : pendingCrossings.getFirst();
          float beforeYaw = first == null ? entity.getYRot() : first.beforeYaw();
          float beforePitch = first == null ? entity.getXRot() : first.beforePitch();
          float playerYaw = rider == null ? player.getYRot() : rider.beforeYaw();
          float playerPitch = rider == null ? player.getXRot() : rider.beforePitch();
          var ownerRoute = pendingCrossings.stream().map(PortalEntityMovement.Crossing::link).toList();
          pendingCrossings.clear();
          var input =
              new PlayerPortalMovePayload(
                  ++sequence,
                  entity.getId(),
                  entity.getUUID(),
                  result.mover(),
                  result.beforeFeet(),
                  result.requested(),
                  result.beforeVelocity(),
                  result.sneaking(),
                  result.afterFeet(),
                  PortalPassagePose.scale(player),
                  beforeYaw,
                  beforePitch,
                  playerYaw,
                  playerPitch,
                  false,
                  player.getPose(),
                  PortalPassagePose.scale(player));
          ownerMoves.predicted(input.sequence(), ownerRoute);
          if (entity == player) pendingMoves.add(input);
          else {
            flushMovement();
            ClientNetworking.sendToServer(input);
          }
        });
    registration.register(
        PlayerPortalMoveAckPayload.TYPE,
        (packet, context) -> {
          if (packet.sequence() <= acknowledged) return;
          acknowledged = packet.sequence();
          if (context.player == null) return;
          boolean awaiting = ownerMoves.hasPendingCrossings();
          var route = ownerMoves.acknowledged(packet.sequence(), packet.accepted(), packet.crossings());
          applyOwnerMoves(context.player, route);
          PortalCameraController.correctSceneRoute(route);
          if (packet.accepted()) {
            if (!ownerMoves.hasPendingCrossings() && (awaiting || !packet.crossings().isEmpty())) {
              long deadline = packet.resumeLoadingAt();
              if (awaiting && deadline > 0) deadline = Math.max(deadline, context.level.getGameTime());
              PortalViewHorizon.acceptLoadingDeadline(deadline);
            }
          } else {
            positionCorrection = new PortalPositionCorrectionPayload(packet.resumeLoadingAt(), 0);
            PortalPassagePose.set(context.player, packet.poseScale());
          }
        });
    registration.register(
        EntityPortalCrossingPayload.TYPE,
        (packet, context) -> receive(packet));
  }

  private static void receive(EntityPortalCrossingPayload packet) {
    var client = Minecraft.getInstance();
    var entity = client.level == null ? null : client.level.getEntity(packet.entityId());
    if (entity == null || !entity.getUUID().equals(packet.entityUuid())) return;
    boolean owner = entity == client.player
        && (!entity.isPassenger() || entity.getRootVehicle().getControllingPassenger() == entity);
    if (owner) positionCorrection = PortalMovementPackets.ownerCorrection(packet);
    var crossings = EntityPortalState.of(entity).acceptAuthoritative(packet.crossings());
    if (crossings.isEmpty()) return;
    List<PortalLink> undo = List.of();
    if (owner) {
      undo = ownerMoves.corrected();
      applyOwnerMoves(client.player, undo);
      pendingMoves.clear();
      pendingCrossings.clear();
    }
    boolean retired = crossings.stream().anyMatch(crossing -> retired(entity, crossing.link()));
    boolean acknowledged = PortalEntityMovement.acknowledgePredictions(entity, crossings);
    if (retired || !acknowledged) ClientProjectileMovement.reset(entity);
    if (!retired && !acknowledged && !owner
        && (!EntityMotion.locallyControlled(entity)
            || entity == client.player && entity.isPassenger())
        && !PortalixClient.carryController().predicted(entity)) {
      var remote = RemotePortalInterpolation.forCrossing(entity);
      if (remote != null) {
        remote.receive(packet, crossings);
        return;
      }
    }
    RemotePortalInterpolation.finishAccepted(entity);
    EntityMotion.cancelInterpolation(entity);
    boolean pending = EntityPortalState.of(entity).hasPredictions();
    boolean predicted = acknowledged && (pending
        || !retired && ClientProjectileMovement.confirmed(entity, packet.position(), packet.velocity()));
    if (owner && !acknowledged) {
      PortalCameraController.correctSceneRoute(undo);
      PortalCameraController.correctSceneRoute(crossings.stream().map(PortalEntityMovement.Crossing::link).toList());
    }
    if (!retired && !owner && !pending && !predicted) {
      if (!acknowledged) PortalEntityPlayback.receive(entity, crossings, packet.position());
      else if (!EntityPortalState.of(entity).cameraHistory().hasRenderPosition(entity.tickCount))
        PortalEntityPlayback.receive(entity, List.of(), packet.position());
    }
    for (var crossing : crossings) {
      if (!acknowledged) {
        PortalMotionHistory.receiveCrossing(entity, crossing);
        if (owner || retired) PortalEntityMovement.completeAcceptedCrossing(entity, crossing);
        else PortalEntityMovement.reconcileCrossing(entity, crossing, crossing.previousFeet());
      }
      PortalixClient.carryController().crossed(entity, crossing.link());
    }
    if (predicted) return;
    PortalPassagePose.set(entity, packet.poseScale());
    PortalMovementPackets.setPosition(entity, packet.position());
    entity.setDeltaMovement(packet.velocity());
    PortalMotionHistory.applyRotation(entity, packet.yaw(), packet.pitch(), packet.headYaw(), packet.bodyYaw());
    if (retired && !carriesLocalCamera(entity)) {
      PortalixClient.carryController().teleport(entity, packet.position());
      PortalEntityPlayback.reset(entity);
      EntityPortalState.of(entity).resetCamera();
      entity.setOldPosAndRot();
    }
    PortalMovementPackets.resetMinecartInterpolation(entity);
  }

  static boolean retired(Entity entity, PortalLink link) {
    return PortalTopology.find(entity.level(), link.entrance().identity(), link.generation()) == null;
  }

  static void portalsRetired(Entity entity) {
    PortalixClient.carryController().portalsRetired(entity);
    var remote = RemotePortalInterpolation.of(entity);
    if (remote != null && remote.active()
        && remote.pendingCrossings().stream().anyMatch(crossing -> retired(entity, crossing.link())))
      remote.finishAtTarget();
    var last = EntityPortalState.of(entity).lastCrossing();
    if (last != null && retired(entity, last.link()) && !carriesLocalCamera(entity)) {
      PortalEntityPlayback.reset(entity);
      EntityPortalState.of(entity).resetCamera();
    }
  }

  static boolean carriesLocalCamera(Entity entity) {
    var player = Minecraft.getInstance().player;
    return player != null && (entity == player || entity.hasIndirectPassenger(player));
  }

  private static void applyOwnerMoves(Player player, List<PortalLink> crossings) {
    for (var crossing : crossings) {
      CarryBindings.ownerCrossed(player, PortalLinkId.fromLink(crossing));
      ProjectilePortalMovement.ownerCrossed(player, crossing);
    }
  }

  public static void corrected(Entity entity) {
    PortalEntityPlayback.reset(entity);
    ClientProjectileMovement.reset(entity);
    if (entity != Minecraft.getInstance().player) return;
    var changes = ownerMoves.corrected();
    applyOwnerMoves((Player) entity, changes);
    if (positionCorrection != null) PortalCameraController.correctSceneRoute(changes);
    pendingCrossings.clear();
    pendingMoves.clear();
  }

  public static boolean awaitingCrossing() {
    return ownerMoves.hasPendingCrossings();
  }

  public static void restoreTeleportFrame(Entity entity) {
    if (entity != Minecraft.getInstance().player || !awaitingCrossing() || hasPositionCorrection()) return;
    // A native teleport sent before the server receives our move still uses the entrance frame.
    var position = entity.position();
    var previous = PortalMovementPackets.previousPosition(entity);
    var movement = entity.getDeltaMovement();
    float yaw = entity.getYRot(), pitch = entity.getXRot();
    float oldYaw = entity.yRotO, oldPitch = entity.xRotO;
    for (var link : ownerMoves.ownerRoute(acknowledged, List.of())) {
      var transform = link.transform();
      position = transform.point(position);
      previous = transform.point(previous);
      movement = transform.vector(movement);
      var angles = PortalLookAngles.transform(transform, yaw, pitch);
      var oldAngles = PortalLookAngles.transform(transform, oldYaw, oldPitch);
      yaw = angles.yaw();
      pitch = angles.pitch();
      oldYaw = oldAngles.yaw();
      oldPitch = oldAngles.pitch();
    }
    entity.setPos(position);
    entity.setDeltaMovement(movement);
    entity.setYRot(yaw);
    entity.setXRot(pitch);
    PortalMovementPackets.restorePreviousPose(entity, previous, oldYaw, oldPitch);
  }

  public static @Nullable PortalPositionCorrectionPayload positionCorrection() {
    return positionCorrection;
  }

  public static boolean hasPositionCorrection() {
    return positionCorrection != null;
  }

  public static void positionCorrected() {
    if (positionCorrection == null) {
      PortalCameraController.reset();
    } else {
      PortalCameraController.resetPose();
      PortalViewHorizon.correctLoading(positionCorrection.resumeLoadingAt(), positionCorrection.arrivalRadius());
      positionCorrection = null;
    }
  }

  public static void clear() {
    ClientProjectileMovement.clear();
    PortalEntityPlayback.clear();
    positionCorrection = null;
    ownerMoves.clear();
    pendingMoves.clear();
    pendingCrossings.clear();
    sequence = 0;
    acknowledged = 0;
  }

  public static void flushMovement() {
    var player = Minecraft.getInstance().player;
    if (player == null || pendingMoves.isEmpty()) return;
    for (int i = 0; i < pendingMoves.size(); i++) {
      var input = pendingMoves.get(i);
      if (i == pendingMoves.size() - 1)
        input = input.withFinalPose(player.getPose(), PortalPassagePose.scale(player));
      ClientNetworking.sendToServer(input);
    }
    pendingMoves.clear();
  }
}
