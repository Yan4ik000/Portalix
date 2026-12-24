package dev.portalix.gametest.movement;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.gametest.movement.mixin.RegistryAccess;
import dev.portalix.gametest.movement.mixin.ServerSessionAccess;
import dev.portalix.server.portal.GunPortalRegistry;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Server thread only. Uses the active registry, including placement, updates and owner tracking. */
public final class Portals {
  private Portals() {}

  public static GunPortalRegistry registry() {
    return ((RegistryAccess) (Object) ServerSessionAccess.session()).registry();
  }

  public static PortalLink pair(ServerPlayer player, PortalEndpoint entrance, PortalEndpoint exit) {
    var stack = player.getMainHandItem();
    if (stack.isEmpty()) return pair(player, UUID.randomUUID(), PortalGunVariant.STANDARD, entrance, exit);
    return pair(player, PortalGunIdentity.ensure(stack), PortalGunVariant.of(stack), entrance, exit);
  }

  public static PortalLink pair(ServerPlayer player, UUID gun, PortalGunVariant variant,
                                PortalEndpoint entrance, PortalEndpoint exit) {
    registry().clear(gun);
    return replace(player, gun, variant, entrance, exit);
  }

  static PortalLink replace(ServerPlayer player, UUID gun, PortalGunVariant variant,
                            PortalEndpoint entrance, PortalEndpoint exit) {
    var registry = registry();
    if (!registry.apply(player, gun, PortalColor.BLUE, entrance, variant, player::isAlive))
      throw new AssertionError("Failed to install entrance at " + entrance);
    if (!registry.apply(player, gun, PortalColor.ORANGE, exit, variant, player::isAlive))
      throw new AssertionError("Failed to install exit at " + exit);
    return PortalTopology.links(player.level()).stream()
        .filter(link -> link.gun().equals(gun) && link.entrance().endpoint().equals(entrance)
            && link.exit().endpoint().equals(exit))
        .findFirst().orElseThrow(() -> new AssertionError("Server did not publish the linked portals"));
  }
}
