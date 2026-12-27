package dev.portalix.server;

import dev.portalix.portal.traversal.PortalCrossingSync;
import java.util.List;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;

public final class EntityPositionSync {
  private EntityPositionSync() {}

  public static void requestUpdate(Entity entity) {
    entity.needsSync = true;
  }

  public static void sendDisplacement(Entity member) {
    var packet = ClientboundTeleportEntityPacket.teleport(
        member.getId(), PositionMoveRotation.of(member), Set.of(), member.onGround());
    for (var observer : EntityObservers.tracking(member))
      PortalCrossingSync.sendAfterCrossing(member, observer, packet);
  }

  public static void merge(
      List<Packet<? super ClientGamePacketListener>> tracked,
      List<Packet<? super ClientGamePacketListener>> pending) {
    tracked.addAll(pending);
  }
}
