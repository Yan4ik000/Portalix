package dev.portalix.paper;

import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.EntityPortalDataPayload;
import dev.portalix.portal.traversal.PortalCrossingSync;
import dev.portalix.server.EntityObservers;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public interface PaperPortalData {
  EntityPortalDataPayload.@Nullable State portalix$portalData(boolean initial);

  static void sendInitial(Entity entity, ServerPlayer observer, Consumer<Packet<? super ClientGamePacketListener>> packets) {
    if (!(entity instanceof PaperPortalData data)) return;
    var state = data.portalix$portalData(true);
    if (state != null && ModNetworking.canPlayerReceive(observer, EntityPortalDataPayload.TYPE))
      packets.accept(new ClientboundCustomPayloadPacket(
          new EntityPortalDataPayload(entity.getId(), entity.getUUID(), state)));
  }

  static void sync(Entity entity) {
    if (!(entity instanceof PaperPortalData data)) return;
    var state = data.portalix$portalData(false);
    if (state == null) return;
    // Interpolation needs the whole mount's crossing before its passengers change dimensions.
    if (entity.isPassenger() || !entity.getPassengers().isEmpty())
      PortalCrossingSync.afterPassengerUpdates(entity, () -> broadcast(entity, state));
    else broadcast(entity, state);
  }

  private static void broadcast(Entity entity, EntityPortalDataPayload.State state) {
    var packet = new EntityPortalDataPayload(entity.getId(), entity.getUUID(), state);
    for (var observer : EntityObservers.tracking(entity)) send(observer, packet);
    if (entity instanceof ServerPlayer player) send(player, packet);
  }

  private static void send(ServerPlayer observer, EntityPortalDataPayload packet) {
    if (ModNetworking.canPlayerReceive(observer, packet.type())) ModNetworking.sendToPlayer(observer, packet);
  }
}
