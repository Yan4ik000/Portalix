package dev.portalix.client.portal;

import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.network.portal.PortalViewReadyPayload;
import dev.portalix.network.portal.PortalViewStatusPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.traversal.PortalTraversalReadiness;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

public final class PortalViewReadiness {
  private static final Long2ObjectOpenHashMap<Ready> notified = new Long2ObjectOpenHashMap<>();
  private static List<PortalLink> checkedLinks = List.of();
  private static boolean chunksChanged;

  private PortalViewReadiness() {}

  public static void register() {
    PortalTraversalReadiness.setClientReadiness((entity, link) -> checkAndNotifyReady(link));
  }

  public static void registerNetworking(ClientNetworking.Registration registration) {
    registration.register(PortalViewStatusPayload.TYPE, (packet, client) -> {
      PortalixClient.ensureSession(client);
      var known = notified.get(packet.entrance());
      if (known != null && known.generation == packet.generation()) {
        known.confirmed = packet.ready();
      } else if (packet.ready() && client.level != null) {
        var link = PortalTopology.find(client.level, packet.entrance(), packet.generation());
        if (link != null) registerIfLoaded(client.level, link, true);
      }
    });
  }

  /**
   * Returns whether {@code link} is confirmed ready for traversal.
   *
   * <p>If the exit core chunks are already loaded and not yet registered, this also records
   * the link and notifies the server (sending {@link PortalViewStatusPayload} when supported,
   * or the legacy {@link PortalViewReadyPayload} otherwise).
   */
  public static boolean checkAndNotifyReady(PortalLink link) {
    var level = Minecraft.getInstance().level;
    var registration = level == null ? null : registerIfLoaded(level, link, false);
    return registration != null && registration.confirmed;
  }

  public static void tick(Minecraft client) {
    if (client.level == null) return;
    var links = PortalTopology.links(client.level);
    if (links != checkedLinks) {
      var entries = notified.long2ObjectEntrySet().fastIterator();
      while (entries.hasNext()) {
        var entry = entries.next();
        if (PortalTopology.find(client.level, entry.getLongKey(), entry.getValue().generation) == null)
          entries.remove();
      }
      checkedLinks = links;
    } else if (!chunksChanged) {
      return;
    }
    chunksChanged = false;
    for (var link : links) registerIfLoaded(client.level, link, false);
  }

  public static void chunkLoaded() {
    chunksChanged = true;
  }

  public static void chunkForgotten(ChunkPos position) {
    // A registration certifies that these columns stay resident until one is dropped.
    notified.values().removeIf(ready ->
        ready.center.getChessboardDistance(position) <= PortalViewLimits.CORE_RADIUS);
  }

  private static @Nullable Ready registerIfLoaded(ClientLevel level, PortalLink link, boolean confirmed) {
    long entrance = link.entrance().identity(), generation = link.generation();
    var known = notified.get(entrance);
    if (known != null && known.generation == generation) return known;
    var center = PortalViewLimits.frontColumn(link.exit().endpoint());
    var chunks = level.getChunkSource();
    if (!PortalViewLimits.hasExitCore(center, key ->
        chunks.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false) != null)) return null;
    boolean serverConfirms = ClientNetworking.canServerReceive(PortalViewStatusPayload.TYPE);
    known = new Ready(generation, center, confirmed || !serverConfirms);
    notified.put(entrance, known);
    if (confirmed) return known;
    ClientNetworking.sendToServer(serverConfirms
        ? new PortalViewStatusPayload(entrance, generation, true) : new PortalViewReadyPayload(entrance, generation));
    return known;
  }

  public static void clear() {
    notified.clear();
    checkedLinks = List.of();
    chunksChanged = false;
  }

  private static final class Ready {
    final long generation;
    final ChunkPos center;
    boolean confirmed;

    Ready(long generation, ChunkPos center, boolean confirmed) {
      this.generation = generation;
      this.center = center;
      this.confirmed = confirmed;
    }
  }
}
