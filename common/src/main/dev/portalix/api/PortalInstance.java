package dev.portalix.api;

import dev.portalix.item.PortalGunVariant;

public record PortalInstance(
    PortalEndpoint endpoint, long bornTick, long identity, PortalGunVariant variant) {}
