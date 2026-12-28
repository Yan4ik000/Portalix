package dev.portalix.client;

import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.client.carry.CarriedSong;
import dev.portalix.client.particle.PortalPickupEvent;
import dev.portalix.network.carry.CarryBlockPayload;
import dev.portalix.network.carry.CarryGrabPayload;
import dev.portalix.network.carry.CarryReleasePayload;
import dev.portalix.network.carry.CarrySongPayload;
import dev.portalix.network.carry.CarryStatePayload;
import dev.portalix.network.gun.GunEventPayload;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.GunStatePayload;
import dev.portalix.network.gun.PortalImpactPayload;
import dev.portalix.network.portal.PortalOwnedStatePayload;
import dev.portalix.network.portal.PortalPickupPayload;
import dev.portalix.network.portal.PortalStatePayload;
import dev.portalix.network.portal.PortalViewLimitsPayload;
import java.util.function.BiConsumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

final class ClientPayloadHandlers {
  private ClientPayloadHandlers() {}

  static void register(ClientNetworking.Registration registration) {
    registerReceiver(registration, CarryBlockPayload.TYPE,
        (session, change) -> {
          if (session.level != null) CarriedBlockHandoff.of(session.level).receive(session.level, change);
        });
    registerReceiver(registration, CarrySongPayload.TYPE,
        (session, song) -> {
          if (session.level != null) CarriedSong.resume(session.level, song);
        });
    registerReceiver(registration,
        CarryGrabPayload.TYPE,
        (session, grab) -> session.carryController.grab(grab));
    registerReceiver(registration,
        CarryStatePayload.TYPE,
        (session, update) -> session.carryController.receive(update));
    registerReceiver(registration,
        CarryReleasePayload.TYPE,
        (session, release) -> session.carryController.release(release));
    registerReceiver(registration,
        GunShotPayload.TYPE,
        (session, shot) -> session.shots.onShotFired(shot));
    registerReceiver(registration,
        PortalImpactPayload.TYPE,
        (session, impact) -> session.shots.onPortalImpact(impact));
    registerReceiver(registration,
        PortalStatePayload.TYPE,
        (session, state) -> session.portals.applySnapshot(state));
    registerReceiver(registration,
        PortalOwnedStatePayload.TYPE,
        (session, state) -> session.portals.applySnapshot(state));
    registerReceiver(registration, PortalViewLimitsPayload.TYPE,
        (session, payload) -> session.applyLimits(payload.limits()));
    registerReceiver(registration, GunStatePayload.TYPE, PortalClientSession::applySnapshot);
    registerReceiver(registration, GunEventPayload.TYPE, PortalClientSession::receiveEvent);
    registration.register(PortalPickupPayload.TYPE,
        (pickup, client) -> {
          var connection = client.getConnection();
          if (connection != null) PortalPickupEvent.handle(connection, pickup);
        });
  }

  private static <T extends CustomPacketPayload> void registerReceiver(
      ClientNetworking.Registration registration,
      CustomPacketPayload.Type<T> type,
      BiConsumer<PortalClientSession, T> receiver) {
    registration.register(
        type,
        (payload, context) -> {
          PortalixClient.ensureSession(context);
          receiver.accept(PortalixClient.session(), payload);
        });
  }
}
