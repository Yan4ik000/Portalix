package dev.portalix.network;

import dev.portalix.network.portal.PortalClientTickEndPayload;
import dev.portalix.network.portal.PortalEntityCorrectionPayload;

final class LegacyMovementPayloads {
  private LegacyMovementPayloads() {}

  static void register(ModNetworking.Registration registration) {
    registration.serverbound(PortalClientTickEndPayload.TYPE, PortalClientTickEndPayload.CODEC,
        PortalClientTickEndPayload::receive);
    registration.optionalClientbound(PortalEntityCorrectionPayload.TYPE, PortalEntityCorrectionPayload.CODEC);
  }
}
