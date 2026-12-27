package dev.portalix.server;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.mixin.world.tracking.ChunkMapAccessor;
import dev.portalix.mixin.world.tracking.LevelEntityGetterAccessor;
import dev.portalix.mixin.world.tracking.ServerLevelEntityGetterAccessor;
import dev.portalix.portal.query.PlayerPortalVisibility;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.chunk.LevelChunk;

public final class PortalEntityTracking {
  private PortalEntityTracking() {}

  public static void refreshObserver(ServerPlayer observer) {
    var map = (ChunkMapAccessor) ServerLevels.of(observer).getChunkSource().chunkMap;
    var visibility = PlayerPortalVisibility.of(observer);
    var body = observer.position();
    double range = map.portalix$playerViewDistance(observer) * 16.0;
    double rangeSquared = range * range;
    for (var value : map.portalix$entityTrackers().values()) {
      var tracker = (Tracker) value;
      var entity = tracker.portalix$trackedEntity();
      if (entity == observer) continue;
      if (!tracker.portalix$hasObserver(observer)
          && !(entity instanceof ServerPlayer owner && owner.fishing != null)) {
        var position = entity.position();
        double x = position.x - body.x, z = position.z - body.z;
        // Vanilla additionally clamps this radius by the entity and its passengers.
        if (x * x + z * z > rangeSquared
            && !visibility.eyeWithinHorizontalRange(position, rangeSquared)) continue;
      }
      tracker.updatePlayer(observer);
    }
  }

  public static void refreshDeliveredColumns(ServerPlayer observer, List<LevelChunk> delivered) {
    var visible = PlayerPortalVisibility.of(observer).chunks();
    if (visible.isEmpty() || delivered.isEmpty()) return;
    var level = ServerLevels.of(observer);
    var columns = columns(level);
    var trackers = ((ChunkMapAccessor) level.getChunkSource().chunkMap).portalix$entityTrackers();
    for (var chunk : delivered) {
      long column = ChunkPositions.pack(chunk.getPos());
      if (chunk.getLevel() == level && visible.contains(column))
        refreshColumn(observer, column, columns, trackers);
    }
  }

  public static void refreshForgottenColumns(ServerPlayer observer, long[] forgotten) {
    if (forgotten.length == 0) return;
    var level = ServerLevels.of(observer);
    var columns = columns(level);
    var trackers = ((ChunkMapAccessor) level.getChunkSource().chunkMap).portalix$entityTrackers();
    for (long column : forgotten) refreshColumn(observer, column, columns, trackers);
  }

  public interface Columns {
    void portalix$forEachEntity(long column, Consumer<Entity> action);
  }

  private static Columns columns(ServerLevel level) {
    if (level.getChunkSource().chunkMap instanceof Columns columns) return columns;
    var getter = ((ServerLevelEntityGetterAccessor) level).portalix$getEntities();
    var sections = ((LevelEntityGetterAccessor) getter).portalix$sections();
    return (column, action) -> sections.getExistingSectionsInChunk(column)
        .forEach(section -> section.getEntities().forEach(action));
  }

  private static void refreshColumn(ServerPlayer observer, long column, Columns columns,
      Int2ObjectMap<?> trackers) {
    columns.portalix$forEachEntity(column, entity -> {
      var tracker = (Tracker) trackers.get(entity.getId());
      if (tracker != null) tracker.updatePlayer(observer);
    });
  }

  // Pairing either endpoint sends the mount relation. If the rider arrives first,
  // the vehicle's own pairing will send it once the client can resolve both IDs.
  public static boolean tracksVehicle(Entity vehicle, ServerPlayer observer) {
    if (vehicle == observer) return true;
    var tracker = tracker(vehicle);
    return tracker != null && tracker.portalix$hasObserver(observer);
  }

  public static boolean ownerAvailable(Entity entity, ServerPlayer observer) {
    if (!(entity instanceof FishingHook hook)) return true;
    var owner = hook.getPlayerOwner();
    return owner != null && owner.isAlive() && owner.fishing == hook && owner.level() == hook.level()
        && owner.level() == ServerLevels.of(observer)
        && (owner == observer || owner.broadcastToPlayer(observer) && tracker(owner) != null);
  }

  public static boolean requiredOwner(Entity entity, ServerPlayer observer) {
    if (!(entity instanceof ServerPlayer owner)) return false;
    var hook = owner.fishing;
    if (hook == null || !hook.isAlive() || hook.level() != owner.level()
        || hook.level() != ServerLevels.of(observer) || hook.getPlayerOwner() != owner) return false;
    var tracker = tracker(hook);
    return tracker != null && tracker.portalix$hasObserver(observer);
  }

  public static void updateOwner(Entity entity, ServerPlayer observer) {
    if (!(entity instanceof FishingHook hook)) return;
    var owner = hook.getPlayerOwner();
    if (owner == null || owner == observer || owner.level() != hook.level()
        || owner.level() != ServerLevels.of(observer)) return;
    var tracker = tracker(owner);
    if (tracker != null) tracker.updatePlayer(observer);
  }

  static Tracker tracker(Entity entity) {
    var level = (ServerLevel) entity.level();
    return (Tracker) ((ChunkMapAccessor) level.getChunkSource().chunkMap)
        .portalix$entityTrackers().get(entity.getId());
  }

  public interface Tracker {
    Entity portalix$trackedEntity();

    boolean portalix$hasObserver(ServerPlayer observer);

    void updatePlayer(ServerPlayer observer);
  }
}
