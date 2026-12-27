package dev.portalix.portal.traversal;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public final class PortalTrackingSender implements Consumer<Packet<?>> {
  private final Entity entity;
  private final ServerEntity tracker;
  private final Consumer<Packet<?>> delegate;
  private @Nullable Map<ServerPlayer, List<Packet<? super ClientGamePacketListener>>> updates;

  public PortalTrackingSender(Entity entity, ServerEntity tracker, Consumer<Packet<?>> delegate) {
    this.entity = entity;
    this.tracker = tracker;
    this.delegate = delegate;
  }

  public void begin() {
    updates = PortalCrossingSync.beginTracking(entity);
  }

  public void finish() {
    var completed = updates;
    updates = null;
    if (completed != null) PortalCrossingSync.afterTracking(entity, completed);
  }

  public void clear() {
    updates = null;
  }

  @Override
  public void accept(Packet<?> packet) {
    if (packet instanceof ClientboundMoveEntityPacket move) {
      packet = ProjectileStateSync.initialMovement(entity, tracker, move);
      if (packet == null) return;
    }
    if (!collect(packet, false)) delegate.accept(packet);
  }

  @SuppressWarnings("unchecked")
  public boolean collect(Packet<?> packet, boolean self) {
    if (updates == null) return false;
    PortalCrossingSync.collectTracking(entity, updates,
        (Packet<? super ClientGamePacketListener>) packet, self, null);
    return true;
  }
}
