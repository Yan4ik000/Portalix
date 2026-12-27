package dev.portalix.server;

import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.PortalEntityCorrectionPayload;
import dev.portalix.portal.traversal.PortalCrossingSync;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;

public final class EntityPositionSync {
  private EntityPositionSync() {}

  public static void requestUpdate(Entity entity) {
    entity.hasImpulse = true;
  }

  public static void sendDisplacement(Entity member) {
    // TeleportEntity resets the receiver's delta codec. Relative updates must
    // start at the displaced position on both ends of the connection.
    var tracker = (Tracker) PortalEntityTracking.tracker(member);
    if (tracker != null) tracker.portalix$rebase();
    var packet = new ClientboundTeleportEntityPacket(member);
    var correction = new PortalEntityCorrectionPayload(member.getId(), member.getUUID(), member.getDeltaMovement());
    var bundle = new ClientboundBundlePacket(List.of(packet, new ClientboundCustomPayloadPacket(correction)));
    var vanilla = new ClientboundBundlePacket(List.of(packet, new ClientboundSetEntityMotionPacket(member)));
    for (var observer : EntityObservers.tracking(member))
      PortalCrossingSync.sendAfterCrossing(member, observer,
          ModNetworking.canPlayerReceive(observer, PortalEntityCorrectionPayload.TYPE) ? bundle : vanilla);
  }

  public static void merge(
      List<Packet<? super ClientGamePacketListener>> tracked,
      List<Packet<? super ClientGamePacketListener>> pending) {
    // The 1.21.1 tracker rebases before sendChanges. Apply the absolute position
    // before its relative deltas, with the crossing first in either case.
    if (pending.stream().anyMatch(ClientboundTeleportEntityPacket.class::isInstance))
      tracked.addAll(0, pending);
    else tracked.addAll(pending);
  }

  public interface Tracker extends PortalEntityTracking.Tracker {
    void portalix$rebase();
  }
}
