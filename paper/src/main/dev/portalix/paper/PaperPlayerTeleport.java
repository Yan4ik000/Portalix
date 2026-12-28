package dev.portalix.paper;

import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.portal.traversal.PortalPassengerGroup.Arrival;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Location;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

public final class PaperPlayerTeleport {
  private static final ScopedValue<PaperPlayerTeleport> REDIRECT = ScopedValue.newInstance();
  private final PlayerTeleportEvent event;
  private boolean dispatched;

  private PaperPlayerTeleport(PlayerTeleportEvent event) {
    this.event = event;
  }

  static boolean allowCrossing(List<Arrival> convoy) {
    if (PlayerTeleportEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
    var root = convoy.getFirst().entity();
    var level = root.level();
    for (var member : convoy) {
      if (!(member.entity() instanceof ServerPlayer player)) continue;
      var bukkit = player.getBukkitEntity();
      var feet = member.after();
      var exit = new Location(bukkit.getWorld(), feet.x, feet.y, feet.z, member.yaw(), member.pitch());
      var event = new PlayerTeleportEvent(bukkit, bukkit.getLocation(), exit.clone(), TeleportCause.UNKNOWN);
      if (!event.callEvent()) return false;
      // Listeners may teleport a rider themselves, remove the vehicle or change its seats.
      if (root.isPassenger() || root.level() != level || !root.getSelfAndPassengers().toList().equals(
          convoy.stream().map(Arrival::entity).toList())) return false;
      for (var arrival : convoy) {
        var entity = arrival.entity();
        if (!entity.isAlive() || entity.level() != level || !entity.position().equals(arrival.before())
            || entity instanceof ServerPlayer rider && ServerPlayerMotion.awaitingTeleport(rider)) return false;
      }
      var destination = event.getTo();
      if (destination == null || destination.getWorld() == null) return false;
      if (!destination.equals(exit)) {
        // A changed target no longer describes the rigid portal transform. Paper
        // handles dismounting, dimension changes and the absolute client correction.
        ScopedValue.where(REDIRECT, new PaperPlayerTeleport(event))
            .run(() -> bukkit.teleport(destination, event.getCause()));
        return false;
      }
    }
    return true;
  }

  public static boolean alreadyDispatched(PlayerTeleportEvent next) {
    if (!REDIRECT.isBound()) return false;
    var redirect = REDIRECT.get();
    if (redirect.dispatched) return false;
    var event = redirect.event;
    if (event.getPlayer() != next.getPlayer() || event.getCause() != next.getCause()
        || !event.getTo().equals(next.getTo())) return false;
    // A changed-world listener can start another teleport before this one returns.
    redirect.dispatched = true;
    return true;
  }
}
