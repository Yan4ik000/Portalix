package dev.portalix.neoforge.client;

import dev.portalix.PortalixMod;
import dev.portalix.neoforge.NeoForgeNetworking;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.PaperRegistries;
import it.unimi.dsi.fastutil.ints.Int2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectSortedMap;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.negotiation.NegotiableNetworkComponent;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.RegistrySnapshot;

public final class PaperConfiguration {
  private PaperConfiguration() {}

  public static boolean advertised(Connection connection) {
    return ChannelAttributes.getOrCreateAdHocChannels(connection).contains(PaperRegistries.REPLY.id());
  }

  // Paper can re-enter configuration with a new listener on the same connection.
  // Only a successful registry exchange installs our play channels on an OTHER connection.
  public static boolean verified(Connection connection) {
    if (ChannelAttributes.getConnectionType(connection) != ConnectionType.OTHER) return false;
    var setup = ChannelAttributes.getPayloadSetup(connection);
    return setup != null && setup.getChannels(ConnectionProtocol.PLAY).keySet().stream()
        .anyMatch(id -> id.getNamespace().equals(PortalixMod.MOD_ID));
  }

  // Defer only Portalix's channels until the Paper registry exchange.
  public static List<NegotiableNetworkComponent> checkNow(Connection connection, List<NegotiableNetworkComponent> client) {
    if (!advertised(connection)) return client;
    return client.stream().filter(channel -> !channel.id().getNamespace().equals(PortalixMod.MOD_ID)).toList();
  }

  static void configure(PaperRegistries payload, IPayloadContext context) {
    var connection = context.connection();
    if (!context.listener().getConnectionType().isOther() || verified(connection) || !apply(connection, payload)) {
      context.disconnect(PaperRegistries.incompatibleMessage());
      return;
    }
    context.reply(new PaperRegistries.Reply(ModNetworking.PROTOCOL_VERSION));
  }

  private static boolean apply(Connection connection, PaperRegistries payload) {
    if (!advertised(connection) || !payload.compatible() || !NeoForgeNetworking.canJoin(connection)) return false;
    var snapshots = IntStream.range(0, PaperRegistries.REGISTRIES.size()).boxed().collect(Collectors.toMap(
        i -> PaperRegistryIds.id(PaperRegistries.REGISTRIES.get(i).key()),
        i -> (RegistrySnapshot) new PaperRegistryIds(PaperRegistries.REGISTRIES.get(i), payload.entries().get(i))));
    if (!RegistryManager.applySnapshot(snapshots, false).isEmpty()) {
      RegistryManager.revertToFrozen();
      return false;
    }
    // A non-NeoForge connection starts with an empty payload setup. Its ad-hoc
    // channels only accept optional payloads, even after c:register.
    var channels = NeoForgeNetworking.clientboundChannels().stream().collect(Collectors.toMap(
        Function.identity(), id -> new NetworkChannel(id, Integer.toString(ModNetworking.PROTOCOL_VERSION))));
    ChannelAttributes.setPayloadSetup(connection, new NetworkPayloadSetup(Map.of(ConnectionProtocol.PLAY, channels)));
    return true;
  }

  static <I> Int2ObjectSortedMap<I> ids(List<ResourceKey<?>> entries, Function<ResourceKey<?>, I> identifier,
      Collection<I> local) {
    // Keep client-only entries addressable, but outside the range used on the wire.
    var keys = new LinkedHashSet<I>();
    for (var key : entries) keys.add(identifier.apply(key));
    keys.addAll(local);
    var ids = new Int2ObjectRBTreeMap<I>();
    for (var key : keys) ids.put(ids.size(), key);
    return ids;
  }
}
