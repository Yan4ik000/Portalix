package dev.portalix.carry;

import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalRoutes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class CarryBindings {
  // Every mob can query its holder from a tick worker. Publish both directions together
  // and never hold the writer lock while calling back into the world's entity index.
  private record Index(Map<Integer, Relation> byOwner, Map<UUID, Relation> byTarget) {
    static final Index EMPTY = new Index(Map.of(), Map.of());
  }

  private volatile Index index = Index.EMPTY;

  private static CarryBindings forLevel(Level level) {
    return ((Access) level).portalix$relations();
  }

  public static void bind(Level level, int owner, int target, UUID ownerUuid, UUID targetUuid) {
    bind(level, owner, target, ownerUuid, targetUuid, null);
  }

  public static void bind(Level level, int owner, int target, UUID ownerUuid, UUID targetUuid,
      List<PortalLinkId> route) {
    if (level != null) forLevel(level).bind(owner, target, ownerUuid, targetUuid, route);
  }

  synchronized void bind(int owner, int target, UUID ownerUuid, UUID targetUuid,
      List<PortalLinkId> route) {
    if (owner < 0 || target < 0 || owner == target || ownerUuid == null || targetUuid == null
        || ownerUuid.equals(targetUuid)) return;
    Relation existing = index.byOwner.get(owner);
    if (existing != null && existing.ownerUuid.equals(ownerUuid)
        && existing.targetId == target && existing.targetUuid.equals(targetUuid)) {
      // A gun state snapshot can repeat an existing grab without supplying its route.
      if (route != null) existing.route = List.copyOf(route);
      return;
    }
    var relation = new Relation(owner, target, ownerUuid, targetUuid,
        route == null ? List.of() : List.copyOf(route));
    var owners = new HashMap<Integer, Relation>();
    var targets = new HashMap<UUID, Relation>();
    for (var previous : index.byOwner.values()) {
      if (previous.ownerId == owner || previous.ownerUuid.equals(ownerUuid)
          || previous.targetId == target || previous.targetUuid.equals(targetUuid)) continue;
      owners.put(previous.ownerId, previous);
      targets.put(previous.targetUuid, previous);
    }
    owners.put(owner, relation);
    targets.put(targetUuid, relation);
    index = new Index(Map.copyOf(owners), Map.copyOf(targets));
  }

  public static void unbindOwner(Level level, int owner) {
    if (level == null) return;
    var bindings = forLevel(level);
    bindings.removeRelation(bindings.owner(owner));
  }

  public static void unbindTarget(Entity target) {
    var bindings = forLevel(target.level());
    bindings.removeRelation(bindings.target(target.getId(), target.getUUID()));
  }

  public static void unbindEntity(Level level, Entity entity) {
    if (level != null && entity != null) forLevel(level).unbind(entity.getId(), entity.getUUID());
  }

  void unbind(int id, UUID uuid) {
    if (index.byOwner.isEmpty()) return;
    var owner = owner(id);
    if (owner != null && owner.ownerUuid.equals(uuid)) removeRelation(owner);
    removeRelation(target(id, uuid));
  }

  Relation owner(int id) {
    return index.byOwner.get(id);
  }

  Relation target(int id, UUID uuid) {
    var target = index.byTarget.get(uuid);
    return target != null && target.targetId == id ? target : null;
  }

  void removeRelation(Relation relation) {
    if (relation == null) return;
    synchronized (this) {
      // Validation can finish after a new grab has reused either entity ID.
      if (owner(relation.ownerId) != relation) return;
      if (index.byOwner.size() == 1) {
        index = Index.EMPTY;
        return;
      }
      var owners = new HashMap<>(index.byOwner);
      var targets = new HashMap<>(index.byTarget);
      owners.remove(relation.ownerId);
      targets.remove(relation.targetUuid);
      index = new Index(Map.copyOf(owners), Map.copyOf(targets));
    }
  }

  public static int heldEntityId(Level level, int owner) {
    if (level == null) return -1;
    var bindings = forLevel(level);
    Relation relation = bindings.owner(owner);
    if (relation == null) return -1;
    if (!matchesEntities(relation, level.getEntity(owner), level.getEntity(relation.targetId))) {
      bindings.removeRelation(relation);
      return -1;
    }
    return relation.targetId;
  }

  public static int holderId(Entity target) {
    Level level = target.level();
    var bindings = forLevel(level);
    Relation relation = bindings.target(target.getId(), target.getUUID());
    if (relation == null) return -1;
    var owner = level.getEntity(relation.ownerId);
    var current = level.getEntity(relation.targetId);
    if (!matchesEntities(relation, owner, current)) {
      bindings.removeRelation(relation);
      return -1;
    }
    return owner != null && current == target ? relation.ownerId : -1;
  }

  private static boolean matchesEntities(Relation relation, Entity owner, Entity target) {
    if ((owner != null && !relation.ownerUuid.equals(owner.getUUID()))
        || (target != null && !relation.targetUuid.equals(target.getUUID()))) return false;
    if (owner != null && !owner.isAlive()) return false;
    if (target != null && !target.isAlive()) return false;
    return true;
  }

  public static void clear(Level level) {
    if (level == null) return;
    var bindings = forLevel(level);
    synchronized (bindings) {
      bindings.index = Index.EMPTY;
    }
  }

  /** Returns whether entity-vs-entity collision between {@code first} and {@code second} is suppressed. */
  public static boolean ignores(Entity first, Entity second) {
    return second != null
        && first.level() == second.level()
        && (holderId(first) == second.getId() || holderId(second) == first.getId());
  }

  public static void ownerCrossed(Entity entity, PortalLinkId link) {
    forLevel(entity.level()).crossed(entity.getId(), entity.getUUID(), link, true);
  }

  public static void crossed(Entity entity, PortalLink crossing) {
    var bindings = forLevel(entity.level());
    if (!bindings.index.byOwner.isEmpty())
      bindings.crossed(entity.getId(), entity.getUUID(), PortalLinkId.fromLink(crossing), false);
  }

  // The holder and the held mob may cross on different tick workers. Both ends
  // modify the same path, so each edit must start with the latest published route.
  synchronized void crossed(int id, UUID uuid, PortalLinkId link, boolean ownerOnly) {
    var owner = owner(id);
    if (owner != null && owner.ownerUuid.equals(uuid)) {
      var route = new ArrayList<PortalLinkId>();
      route.add(link.inverse());
      route.addAll(owner.route);
      owner.route = PortalRoutes.simplifyIds(route);
    }
    if (ownerOnly) return;
    var target = target(id, uuid);
    if (target != null) {
      var route = new ArrayList<>(target.route);
      route.add(link);
      target.route = PortalRoutes.simplifyIds(route);
    }
  }

  public static boolean reconnect(Entity target, List<PortalLinkId> expected, List<PortalLink> route) {
    var bindings = forLevel(target.level());
    synchronized (bindings) {
      var relation = bindings.target(target.getId(), target.getUUID());
      if (relation == null || relation.route != expected) return false;
      relation.route = route.stream().map(PortalLinkId::fromLink).toList();
      return true;
    }
  }

  public static List<PortalLinkId> route(Entity target) {
    var relation = forLevel(target.level()).target(target.getId(), target.getUUID());
    return relation == null ? List.of() : relation.route;
  }

  /** Resolves the active portal link route from holder to held entity {@code target}, or {@code null}. */
  public static List<PortalLink> resolve(Entity target) {
    return CarryAnchor.resolveRoute(target, route(target));
  }

  public interface Access {
    CarryBindings portalix$relations();
  }

  static final class Relation {
    final int ownerId, targetId;
    final UUID ownerUuid, targetUuid;
    volatile List<PortalLinkId> route;

    Relation(int owner, int target, UUID ownerUuid, UUID targetUuid, List<PortalLinkId> route) {
      this.route = route;
      this.ownerId = owner;
      this.targetId = target;
      this.ownerUuid = ownerUuid;
      this.targetUuid = targetUuid;
    }
  }
}
