package dev.portalix.client.particle;

import dev.portalix.network.portal.PortalPickupPayload;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PortalPickupParticle extends ItemPickupParticle {
  private final Vec3 start;
  private final Vec3 entry;
  private final Vec3 exit;
  private final Vec3 end;

  public PortalPickupParticle(EntityRenderDispatcher dispatcher, RenderBuffers buffers,
      ClientLevel level, Entity item, Entity target, Vec3 entry, Vec3 exit) {
    super(dispatcher, buffers, level, item, target);
    this.start = item.position();
    this.end = new Vec3(target.getX(), (target.getY() + target.getEyeY()) * .5, target.getZ());
    this.entry = entry;
    this.exit = exit;
  }

  public Vec3 position(double progress) {
    // Both segments describe the pickup at packet time. The collector can change portal frames before it finishes.
    double approach = start.distanceTo(entry), departure = exit.distanceTo(end);
    double distance = progress * progress * (approach + departure);
    if (distance < approach) return start.lerp(entry, distance / approach);
    return departure == 0 ? end : exit.lerp(end, (distance - approach) / departure);
  }

  public static final class Event extends ClientboundTakeItemEntityPacket {
    private final PortalPickupPayload route;

    public Event(PortalPickupPayload route) {
      super(route.itemId(), route.playerId(), route.amount());
      this.route = route;
    }

    public PortalPickupPayload route() {
      return route;
    }
  }
}
