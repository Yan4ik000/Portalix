package dev.portalix.server.portal;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.mixin.world.tracking.ChunkMapAccessor;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.portal.PortalOwnedStatePayload;
import dev.portalix.network.portal.PortalStatePayload;
import dev.portalix.network.portal.PortalStatePayload.Effects;
import dev.portalix.network.portal.PortalViewStatusPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.geometry.PortalEllipse;
import dev.portalix.portal.placement.BlockPortalPlacement;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.query.PlayerPortalVisibility;
import dev.portalix.world.chunk.ChunkDeliveryAccess;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GunPortalRegistry {
  private static final int INVENTORY_SYNC_INTERVAL_TICKS = 10;
  // Half-diagonal of a 1x2 portal surface plus rounding slack for obstacle broadphase queries.
  private static final double PORTAL_BOUNDING_RADIUS = Math.sqrt(5);

  private final MinecraftServer server;

  private record Member(
      PortalInstance portal, UUID owner, String ownerName, PortalSurface.Footprint footprint, long[] columns) {
    PortalEndpoint endpoint() {
      return portal.endpoint();
    }
  }

  public record Placement(
      PortalColor color, PortalGunVariant variant, PortalEndpoint endpoint, UUID owner, String ownerName,
      PortalEndpoint paired) {}

  private record Pair(UUID gun, Member blue, Member orange) {}

  private static final class Subscription {
    final Map<UUID, Pair> known = new HashMap<>();
    final Set<UUID> changedDelivery = new HashSet<>();
    ServerLevel level;
    ChunkTrackingView primaryView = ChunkTrackingView.EMPTY;
  }

  private final Map<UUID, Pair> pairsByGun = new HashMap<>();
  private long nextPortalId;
  private long nextPacketRevision;
  private final Set<UUID> changedGuns = new HashSet<>();
  private final PortalSpatialIndex spatial = new PortalSpatialIndex();
  private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Set<UUID>>> footprints = new HashMap<>();
  private final Map<ResourceKey<Level>, Map<UUID, List<PortalLink>>> linksByLevel = new HashMap<>();
  private final Map<UUID, Subscription> subscriptions = new HashMap<>();

  public GunPortalRegistry(MinecraftServer server) {
    this.server = server;
  }

  public List<Placement> placements() {
    var result = new ArrayList<Placement>();
    for (var pair : pairsByGun.values()) {
      if (pair.blue() != null) result.add(placement(PortalColor.BLUE, pair.blue(), pair.orange()));
      if (pair.orange() != null) result.add(placement(PortalColor.ORANGE, pair.orange(), pair.blue()));
    }
    return result;
  }

  public Placement portalAt(ServerLevel level, BlockHitResult hit) {
    if (hit.getType() != HitResult.Type.BLOCK) return null;
    var columns = footprints.get(level.dimension());
    if (columns == null) return null;
    var pos = hit.getBlockPos();
    var guns = columns.get(ChunkPositions.pack(pos.getX() >> 4, pos.getZ() >> 4));
    if (guns == null) return null;
    for (var gun : guns) {
      var pair = pairsByGun.get(gun);
      if (matches(pair.blue(), level, hit)) return placement(PortalColor.BLUE, pair.blue(), pair.orange());
      if (matches(pair.orange(), level, hit)) return placement(PortalColor.ORANGE, pair.orange(), pair.blue());
    }
    return null;
  }

  private static boolean matches(Member member, ServerLevel level, BlockHitResult hit) {
    return member != null && member.endpoint().dimension().equals(level.dimension())
        && member.footprint.face() == hit.getDirection() && member.footprint.blocks().contains(hit.getBlockPos())
        && new PortalEllipse(member.endpoint(), 0).metric(hit.getLocation()) <= 1;
  }

  private Placement placement(PortalColor color, Member member, Member other) {
    var player = server.getPlayerList().getPlayer(member.owner);
    String name = player == null ? member.ownerName : player.getScoreboardName();
    return new Placement(color, member.portal.variant(), member.endpoint(), member.owner, name,
        other == null ? null : other.endpoint());
  }

  public int hudMask(UUID gun) {
    Pair state = pairsByGun.get(gun);
    if (state == null) return 0;
    return (state.blue() != null ? PortalColor.BLUE.mask() : 0)
        | (state.orange() != null ? PortalColor.ORANGE.mask() : 0);
  }

  public PortalColor latestColor(UUID gun) {
    Pair state = pairsByGun.get(gun);
    if (state == null || state.orange() == null) return PortalColor.BLUE;
    return state.blue() == null || state.orange().portal.identity() > state.blue().portal.identity()
        ? PortalColor.ORANGE
        : PortalColor.BLUE;
  }

  public PortalEndpoint unlinkedEndpoint(ServerPlayer player) {
    var gun = PortalGunIdentity.get(player.getMainHandItem());
    var state = pairsByGun.get(gun);
    if (state == null || state.blue() != null && state.orange() != null) return null;
    var member = state.blue() != null ? state.blue() : state.orange();
    return member.endpoint().dimension().equals(ServerLevels.of(player).dimension())
        ? member.endpoint() : null;
  }

  public boolean occupies(ServerLevel level, BlockPos pos) {
    // The topology only contains linked pairs. A lone portal still needs its backing and opening.
    double reach = PORTAL_BOUNDING_RADIUS;
    for (var gun : spatial.candidates(level.dimension(), pos.getX() - reach, pos.getZ() - reach,
        pos.getX() + 1 + reach, pos.getZ() + 1 + reach)) {
      var pair = pairsByGun.get(gun);
      if (occupies(pair.blue(), level, pos) || occupies(pair.orange(), level, pos)) return true;
    }
    return false;
  }

  private static boolean occupies(Member member, ServerLevel level, BlockPos pos) {
    if (member == null || !member.endpoint().dimension().equals(level.dimension())) return false;
    var footprint = member.footprint();
    return footprint.blocks().contains(pos)
        || footprint.blocks().contains(pos.relative(footprint.face().getOpposite()));
  }

  public List<PortalEndpoint> obstacles(
      UUID gun, PortalColor replacing, ResourceKey<Level> dimension, Vec3 impact) {
    List<PortalInstance> members = new ArrayList<>();

    double reach = Math.sqrt(PortalSurface.MAX_BUMP_DISTANCE_SQUARED) + PORTAL_BOUNDING_RADIUS;
    for (UUID candidate :
        spatial.candidates(
            dimension, impact.x - reach, impact.z - reach, impact.x + reach, impact.z + reach)) {
      var state = pairsByGun.get(candidate);
      for (PortalColor color : PortalColor.values()) {
        var member = color == PortalColor.BLUE ? state.blue() : state.orange();
        if (member != null
            && member.endpoint().dimension().equals(dimension)
            && !(candidate.equals(gun) && replacing == color)
            && member.endpoint().center().distanceToSqr(impact) <= reach * reach)
          members.add(member.portal);
      }
    }
    members.sort(Comparator.comparingLong(PortalInstance::identity));
    return members.stream().map(PortalInstance::endpoint).toList();
  }

  public boolean apply(
      ServerPlayer player,
      UUID gun,
      PortalColor color,
      PortalEndpoint endpoint,
      PortalGunVariant variant,
      BooleanSupplier permitted) {
    if (!permitted.getAsBoolean() || overlaps(gun, color, endpoint)) return false;
    Pair previous = pairsByGun.get(gun);
    var footprint = PortalSurface.placementFootprint(endpoint);
    long idBeforePlacement = nextPortalId;
    BooleanSupplier stillApplicable = () ->
        permitted.getAsBoolean() && previous == pairsByGun.get(gun)
            && (idBeforePlacement == nextPortalId || !overlaps(gun, color, endpoint));
    var blue = previous == null ? null : previous.blue();
    var orange = previous == null ? null : previous.orange();
    var columns = new LongOpenHashSet();
    for (var block : footprint.blocks()) columns.add(ChunkPositions.pack(block.getX() >> 4, block.getZ() >> 4));
    return BlockPortalPlacement.place(player, endpoint, footprint, stillApplicable, () -> {
      var portal = new PortalInstance(endpoint, server.getTickCount(), ++nextPortalId, variant);
      var member = new Member(portal, player.getUUID(), player.getScoreboardName(), footprint, columns.toLongArray());
      update(gun, color == PortalColor.BLUE ? member : blue, color == PortalColor.ORANGE ? member : orange);
    });
  }

  private boolean overlaps(UUID gun, PortalColor color, PortalEndpoint endpoint) {
    return obstacles(gun, color, endpoint.dimension(), endpoint.center()).stream()
        .anyMatch(other -> PortalSurface.overlapsPortal(endpoint, other));
  }

  private void update(UUID gun, Member blue, Member orange) {
    update(gun, blue, orange, this::publishLinks);
  }

  private void update(UUID gun, Member blue, Member orange, Consumer<ResourceKey<Level>> linksChanged) {
    Pair state = new Pair(gun, blue, orange);
    changedGuns.add(gun);
    Pair previous = pairsByGun.get(gun);
    if (previous != null) {
      removeIndex(gun, previous.blue());
      removeIndex(gun, previous.orange());
    }
    if (blue == null && orange == null) pairsByGun.remove(gun);
    else pairsByGun.put(gun, state);
    addIndex(gun, blue);
    addIndex(gun, orange);
    Set<ServerPlayer> observers = new HashSet<>();
    for (var entry : subscriptions.entrySet()) {
      if (entry.getValue().known.containsKey(gun)) {
        var observer = server.getPlayerList().getPlayer(entry.getKey());
        if (observer != null) observers.add(observer);
      }
    }
    for (var player : server.getPlayerList().getPlayers()) {
      if (hasGun(player, gun)) observers.add(player);
    }
    for (var member : new Member[] {blue, orange}) {
      if (member == null) continue;
      var level = server.getLevel(member.endpoint().dimension());
      if (level != null) {
        for (long column : member.columns)
          observers.addAll(level.getChunkSource().chunkMap.getPlayers(ChunkPositions.unpack(column), false));
      }
    }
    // Establish which exits are usable before resolving bodies inside the old openings.
    for (ServerPlayer observer : observers) refreshGun(observer, gun, Effects.NORMAL);
    updateLinks(previous, state, linksChanged);
  }

  private void addIndex(UUID gun, Member member) {
    if (member == null) return;
    spatial.add(gun, member.portal);
    var columns = footprints.computeIfAbsent(member.endpoint().dimension(),
        ignored -> new Long2ObjectOpenHashMap<>());
    for (long column : member.columns)
      columns.computeIfAbsent(column, ignored -> new HashSet<>()).add(gun);
  }

  private void removeIndex(UUID gun, Member member) {
    if (member == null) return;
    spatial.remove(gun, member.portal);
    var dimension = member.endpoint().dimension();
    var columns = footprints.get(dimension);
    if (columns == null) return;
    for (long column : member.columns) {
      var guns = columns.get(column);
      if (guns != null && guns.remove(gun) && guns.isEmpty()) columns.remove(column);
    }
    if (columns.isEmpty()) footprints.remove(dimension);
  }

  private static PortalInstance portal(Member member) {
    return member == null ? null : member.portal;
  }

  private static ResourceKey<Level> linkedDimension(Pair pair) {
    if (pair == null || pair.blue() == null || pair.orange() == null) return null;
    var dimension = pair.blue().endpoint().dimension();
    return dimension.equals(pair.orange().endpoint().dimension()) ? dimension : null;
  }

  private void updateLinks(Pair previous, Pair pair, Consumer<ResourceKey<Level>> linksChanged) {
    var before = linkedDimension(previous);
    var after = linkedDimension(pair);
    var gun = pair.gun();
    if (before != null && !before.equals(after)) {
      var links = linksByLevel.get(before);
      links.remove(gun);
      if (links.isEmpty()) linksByLevel.remove(before);
      linksChanged.accept(before);
    }
    if (after != null) {
      var links = linksByLevel.computeIfAbsent(after, ignored -> new HashMap<>());
      links.put(gun, PortalTopology.linkPair(gun, portal(pair.blue()), portal(pair.orange())));
      linksChanged.accept(after);
    }
  }

  private void publishLinks(ResourceKey<Level> dimension) {
    var level = server.getLevel(dimension);
    if (level == null) return;
    var pairs = linksByLevel.getOrDefault(dimension, Map.of());
    PortalClosureResolver.updateLinks(level, pairs.values().stream().flatMap(List::stream).toList());
  }

  boolean ownsEntrance(UUID player, PortalLink link) {
    var state = pairsByGun.get(link.gun());
    if (state == null) return false;
    long entrance = link.entrance().identity();
    var blue = state.blue();
    var member = blue != null && blue.portal.identity() == entrance ? blue : state.orange();
    return member != null && member.portal.identity() == entrance && member.owner.equals(player);
  }

  private void send(ServerPlayer observer, Pair state, Effects effects) {
    boolean ownership = ModNetworking.canPlayerReceive(observer, PortalOwnedStatePayload.TYPE);
    if (!ownership && !ModNetworking.canPlayerReceive(observer, PortalStatePayload.TYPE)) return;
    var snapshot = new PortalStatePayload(state.gun(), ++nextPacketRevision, server.getTickCount(),
        portal(state.blue()), portal(state.orange()), effects);
    CustomPacketPayload payload = snapshot;
    if (ownership) {
      UUID player = observer.getUUID();
      int mask = 0;
      if (state.blue() != null && player.equals(state.blue().owner)) mask |= PortalColor.BLUE.mask();
      if (state.orange() != null && player.equals(state.orange().owner)) mask |= PortalColor.ORANGE.mask();
      payload = new PortalOwnedStatePayload(snapshot, mask);
    }
    var status = readyReplacement(observer, state);
    if (status == null) ModNetworking.sendToPlayer(observer, payload);
    else observer.connection.send(new ClientboundBundlePacket(List.of(
        new ClientboundCustomPayloadPacket(payload), new ClientboundCustomPayloadPacket(status))));
  }

  private static PortalViewStatusPayload readyReplacement(ServerPlayer observer, Pair state) {
    var level = ServerLevels.of(observer);
    if (!level.dimension().equals(linkedDimension(state))
        || !ModNetworking.canPlayerReceive(observer, PortalViewStatusPayload.TYPE)) return null;
    var visibility = PlayerPortalVisibility.of(observer);
    var delivery = (ChunkDeliveryAccess) observer.connection.chunkSender;
    // A move through the unchanged entrance can already be in flight when the exit moves.
    // Reuse the terrain delivery only if no column is missing or awaiting a refresh.
    for (var link : PortalTopology.linkPair(state.gun(), portal(state.blue()), portal(state.orange()))) {
      if (!visibility.replacingReadyExit(link) || !PortalViewLimits.hasExitCore(link.exit().endpoint(),
          key -> delivery.portalix$received(level, key))) continue;
      visibility.ready(link);
      return new PortalViewStatusPayload(link.entrance().identity(), link.generation(), true);
    }
    return null;
  }

  public void synchronize(ServerPlayer observer) {
    refresh(observer, true);
  }

  public void observerMoved(ServerPlayer observer) {
    if (pairsByGun.isEmpty()) return;
    var subscription = subscription(observer);
    var level = ServerLevels.of(observer);
    var primaryView = observer.getChunkTrackingView();
    if (subscription.level != level || !subscription.primaryView.equals(primaryView)) {
      subscription.level = level;
      subscription.primaryView = primaryView;
      refresh(observer, false);
    }
  }

  public void chunkDeliveryChanged(ServerPlayer observer, long column) {
    var columns = footprints.get(ServerLevels.of(observer).dimension());
    if (columns == null) return;
    var guns = columns.get(column);
    if (guns != null) subscription(observer).changedDelivery.addAll(guns);
  }

  public void observePortal(ServerPlayer observer, UUID gun) {
    refreshGun(observer, gun, Effects.NONE);
  }

  private boolean near(ServerPlayer observer, Member member) {
    if (member == null) return false;
    var level = ServerLevels.of(observer);
    if (!member.endpoint().dimension().equals(level.dimension())) return false;
    var chunks = (ChunkMapAccessor) level.getChunkSource().chunkMap;
    for (long column : member.columns)
      if (chunks.portalix$isChunkTracked(observer, ChunkPos.getX(column), ChunkPos.getZ(column))) return true;
    return false;
  }

  private Subscription subscription(ServerPlayer observer) {
    return subscriptions.computeIfAbsent(observer.getUUID(), key -> new Subscription());
  }

  private void refreshGun(ServerPlayer observer, UUID gun, Effects effects) {
    var known = subscription(observer).known;
    Pair state = pairsByGun.get(gun);
    boolean wanted =
        state != null
            && (hasGun(observer, gun)
                || near(observer, state.blue())
                || near(observer, state.orange()));
    if (wanted) {
      if (known.put(gun, state) != state) send(observer, state, effects);
    } else if (known.remove(gun) != null) {
      send(observer, new Pair(gun, null, null), effects);
    }
  }

  private void refresh(ServerPlayer observer, boolean force) {
    if (pairsByGun.isEmpty()) return;
    var known = subscription(observer).known;
    Set<UUID> inventory = collectInventoryGuns(observer);
    Set<UUID> candidates = collectCandidates(observer, known.keySet(), inventory);
    Map<UUID, Pair> wanted = new HashMap<>();
    for (var gun : candidates) {
      var state = pairsByGun.get(gun);
      if (state != null && (inventory.contains(gun) || near(observer, state.blue()) || near(observer, state.orange())))
        wanted.put(gun, state);
    }
    for (UUID gun : known.keySet()) {
      if (!wanted.containsKey(gun)) send(observer, new Pair(gun, null, null), Effects.NONE);
    }
    for (var entry : wanted.entrySet()) {
      if (force || known.get(entry.getKey()) != entry.getValue())
        send(observer, entry.getValue(), Effects.NONE);
    }
    known.clear();
    known.putAll(wanted);
  }

  private static Set<UUID> collectInventoryGuns(ServerPlayer observer) {
    Set<UUID> inventory = new HashSet<>();
    for (int slot = 0; slot < observer.getInventory().getContainerSize(); slot++) {
      UUID gun = PortalGunIdentity.get(observer.getInventory().getItem(slot));
      if (gun != null) inventory.add(gun);
    }
    return inventory;
  }

  private Set<UUID> collectCandidates(ServerPlayer observer, Set<UUID> known, Set<UUID> inventory) {
    Set<UUID> candidates = new HashSet<>(known);
    candidates.addAll(inventory);
    var level = ServerLevels.of(observer);
    var columns = footprints.get(level.dimension());
    if (columns == null) return candidates;
    var primaryView = observer.getChunkTrackingView();
    var delivered = ((ChunkDeliveryAccess) observer.connection.chunkSender).portalix$presentColumns(level);
    // Walk the smaller side: either the player's tracking area plus delivered portal columns,
    // or all active portal footprint columns in this dimension.
    if (primaryView instanceof ChunkTrackingView.Positioned positioned
        && columns.size() > delivered.size() + primaryArea(positioned)) {
      int radius = positioned.viewDistance() + 1;
      var center = positioned.center();
      for (int x = ChunkPositions.x(center) - radius; x <= ChunkPositions.x(center) + radius; x++) {
        for (int z = ChunkPositions.z(center) - radius; z <= ChunkPositions.z(center) + radius; z++) {
          var guns = columns.get(ChunkPositions.pack(x, z));
          if (guns != null) candidates.addAll(guns);
        }
      }
      for (long column : delivered) {
        var guns = columns.get(column);
        if (guns != null) candidates.addAll(guns);
      }
    } else {
      var entries = columns.long2ObjectEntrySet().fastIterator();
      while (entries.hasNext()) {
        var entry = entries.next();
        long column = entry.getLongKey();
        if (delivered.contains(column) || primaryView.contains(ChunkPos.getX(column), ChunkPos.getZ(column)))
          candidates.addAll(entry.getValue());
      }
    }
    return candidates;
  }

  private static int primaryArea(ChunkTrackingView.Positioned view) {
    // Positioned views cover a square with a 1-chunk margin on each side (+3 across).
    int width = 2 * view.viewDistance() + 3;
    return width * width;
  }

  public void forget(UUID observer) {
    subscriptions.remove(observer);
  }

  public Set<UUID> tick() {
    for (var state : new ArrayList<>(pairsByGun.values())) {
      Member blue = validate(state.blue());
      Member orange = validate(state.orange());
      if (blue != state.blue() || orange != state.orange()) {
        update(state.gun(), blue, orange);
      }
    }
    boolean inventoryCheck = server.getTickCount() % INVENTORY_SYNC_INTERVAL_TICKS == 0;
    for (var observer : server.getPlayerList().getPlayers()) {
      var subscription = subscriptions.get(observer.getUUID());
      if (inventoryCheck) refresh(observer, false);
      else if (subscription != null)
        for (var gun : subscription.changedDelivery) refreshGun(observer, gun, Effects.NONE);
      if (subscription != null) subscription.changedDelivery.clear();
    }
    Set<UUID> changed = Set.copyOf(changedGuns);
    changedGuns.clear();
    return changed;
  }

  private Member validate(Member member) {
    return member != null && BlockPortalPlacement.isValid(server, member.endpoint(), member.footprint)
        ? member
        : null;
  }

  public boolean close(UUID gun, PortalColor color) {
    Pair pair = pairsByGun.get(gun);
    if (pair == null) return false;
    boolean blue = color == PortalColor.BLUE;
    if ((blue ? pair.blue() : pair.orange()) == null) return false;
    update(gun, blue ? null : pair.blue(), blue ? pair.orange() : null);
    return true;
  }

  public boolean clear(UUID gun) {
    if (!pairsByGun.containsKey(gun)) return false;
    update(gun, null, null);
    return true;
  }

  public int clearOwnedBy(Predicate<UUID> matches) {
    int closed = 0;
    var changedLevels = new LinkedHashSet<ResourceKey<Level>>();
    for (var pair : new ArrayList<>(pairsByGun.values())) {
      // The gun can change hands between shots. Keep the other player's endpoint intact.
      boolean blue = pair.blue() != null && matches.test(pair.blue().owner);
      boolean orange = pair.orange() != null && matches.test(pair.orange().owner);
      if (!blue && !orange) continue;
      update(pair.gun(), blue ? null : pair.blue(), orange ? null : pair.orange(), changedLevels::add);
      if (blue) closed++;
      if (orange) closed++;
    }
    // Resolve bodies against the exits that survive the whole command or logout.
    changedLevels.forEach(this::publishLinks);
    return closed;
  }

  private static boolean hasGun(ServerPlayer player, UUID gun) {
    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
      if (gun.equals(PortalGunIdentity.get(player.getInventory().getItem(slot)))) return true;
    }
    return false;
  }

  public void clearAll() {
    clearOwnedBy(id -> true);
    subscriptions.clear();
    spatial.clear();
    footprints.clear();
    changedGuns.clear();
  }
}
