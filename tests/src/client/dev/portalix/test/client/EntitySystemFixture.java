package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarryBindings;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalixIdentity;
import dev.portalix.item.PortalixVariant;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.placement.PortalSurface;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.portal.traversal.PortalItemRotation;
import dev.portalix.server.portal.GunPortalRegistry;
import dev.portalix.test.TestContent;
import dev.portalix.test.TestEntityTypes;
import dev.portalix.test.mixin.PortalServerSessionAccessor;
import dev.portalix.test.mixin.PortalServerEventsAccessor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class EntitySystemFixture implements AutoCloseable {
  enum Layout { WALLS, WALL_TO_FLOOR, FLOOR_TO_WALL }
  enum Kind { ITEM, CHICKEN, SNOWBALL, ARROW, TRIDENT, PIG }
  record Ref(int id, UUID uuid, Kind kind) {}
  record Observation(Vec3 position, Vec3 velocity, boolean crossed, int heldBy,
                     Quaternionf rotation, boolean alive, Vec3 ownerPosition) {}

  static final Vec3 OBSERVER = new Vec3(152.5, 100, 500.5);
  static final Vec3 BLUE = new Vec3(144.5, 101, 516);
  static final Vec3 ORANGE = new Vec3(160.5, 101, 516);
  final Layout layout;
  final ServerPlayer owner;
  final ServerLevel level;
  final UUID gunId;
  final long portalGeneration;
  private final GunPortalRegistry registry;
  private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
  private final List<Entity> actors = new ArrayList<>();
  private final List<ItemStack> inventory = new ArrayList<>();
  private final Vec3 playerPosition;
  private final Vec3 playerVelocity;
  private final float yaw;
  private final float pitch;
  private final GameType gameMode;
  private boolean closed;

  EntitySystemFixture(ServerPlayer owner) {
    this(owner, Layout.WALLS);
  }

  EntitySystemFixture(ServerPlayer owner, Layout layout) {
    this.owner = owner;
    this.layout = layout;
    level = owner.level();
    for (int slot = 0; slot < owner.getInventory().getContainerSize(); slot++)
      inventory.add(owner.getInventory().getItem(slot).copy());
    playerPosition = owner.position();
    playerVelocity = owner.getDeltaMovement();
    yaw = owner.getYRot();
    pitch = owner.getXRot();
    gameMode = owner.gameMode.getGameModeForPlayer();
    var session = PortalServerEventsAccessor.portalix$session();
    registry = ((PortalServerSessionAccessor) (Object) session).portalix$registry();
    var gun = new ItemStack(ModItems.gun(PortalixVariant.STANDARD));
    gunId = PortalixIdentity.ensure(gun);
    try {
      for (int x = 8; x <= 10; x++) for (int z = 31; z <= 32; z++) level.getChunk(x, z);
      for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(136, 99, 497), new BlockPos(168, 105, 521)))
        block(pos, pos.getY() == 99 ? Blocks.QUARTZ_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
      var backdrop = TestContent.concrete(DyeColor.GRAY).defaultBlockState();
      for (int x : new int[] {144, 160})
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(x - 2, 100, 496), new BlockPos(x + 2, 105, 496)))
          block(pos, backdrop);
      owner.setItemSlot(EquipmentSlot.MAINHAND, gun);
      owner.setDeltaMovement(Vec3.ZERO);
      check(owner.teleportTo(level, OBSERVER.x, OBSERVER.y, OBSERVER.z, Set.of(), 0, 0, true),
          "Entity scene observer setup failed");
      for (PortalColor color : PortalColor.values()) {
        Vec3 center = color == PortalColor.BLUE ? BLUE : ORANGE;
        boolean floor = layout == Layout.WALL_TO_FLOOR && color == PortalColor.ORANGE
            || layout == Layout.FLOOR_TO_WALL && color == PortalColor.BLUE;
        var endpoint = new PortalEndpoint(level.dimension(), center,
            floor ? Vec3.Y_AXIS : Vec3.Z_AXIS.scale(-1), floor ? Vec3.Z_AXIS : Vec3.Y_AXIS, 1, 2);
        for (BlockPos pos : PortalSurface.placementFootprint(endpoint).blocks())
          block(pos, Blocks.STONE.defaultBlockState());
        check(registry.apply(owner, gunId, color, endpoint, PortalixVariant.STANDARD, () -> true),
            "Entity scene registry rejected a valid supported portal");
      }
      portalGeneration = PortalTopology.links(level).stream().filter(link -> link.gun().equals(gunId))
          .findFirst().orElseThrow().generation();
    } catch (RuntimeException | Error failure) {
      try { close(); } catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
      throw failure;
    }
  }

  private void block(BlockPos position, BlockState state) {
    BlockPos key = position.immutable();
    blocks.putIfAbsent(key, level.getBlockState(key));
    level.setBlock(key, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
  }

  Ref spawn(Kind kind, Vec3 center) {
    return addEntity(kind, createEntity(kind, center), center);
  }

  private Entity createEntity(Kind kind, Vec3 center) {
    return switch (kind) {
      case ITEM -> new ItemEntity(level, center.x, center.y, center.z, new ItemStack(Items.DIAMOND_BLOCK, 7));
      case CHICKEN -> TestEntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
      case PIG -> TestEntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
      case SNOWBALL -> TestEntityTypes.SNOWBALL.create(level, EntitySpawnReason.COMMAND);
      case ARROW -> TestEntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
      case TRIDENT -> TestEntityTypes.TRIDENT.create(level, EntitySpawnReason.COMMAND);
    };
  }

  private Ref addEntity(Kind kind, Entity entity, Vec3 center) {
    check(entity != null, "Entity scene native factory failed: " + kind);
    entity.setPos(center.subtract(0, entity.getBbHeight() / 2, 0));
    entity.setDeltaMovement(Vec3.ZERO);
    entity.setNoGravity(true);
    if (entity instanceof Mob mob) mob.setNoAi(true);
    if (entity instanceof ItemEntity item) { item.setNeverPickUp(); item.setUnlimitedLifetime(); }
    if (entity instanceof Projectile projectile) projectile.setOwner(owner);
    check(level.addFreshEntity(entity), "Entity scene native spawn failed: " + kind);
    actors.add(entity);
    return new Ref(entity.getId(), entity.getUUID(), kind);
  }

  Entity entity(Ref ref) {
    var actor = level.getEntity(ref.id());
    check(actor != null && actor.getUUID().equals(ref.uuid()), "Entity scene lost actor identity: " + ref);
    return actor;
  }

  void launch(Ref ref) {
    var actor = entity(ref);
    actor.setNoGravity(false);
    if (actor instanceof Mob mob) mob.setNoAi(false);
    if (layout == Layout.FLOOR_TO_WALL) {
      if (actor instanceof Projectile projectile) projectile.shoot(0, -1, ref.kind() == Kind.ARROW ? .25 : 0, 1, 0);
      else actor.setDeltaMovement(0, -.7, 0);
    } else if (actor instanceof Projectile projectile) {
      // Show the arrow shaft in both frame axes even when a shader pack antialiases its edges.
      double rise = ref.kind() == Kind.ARROW ? .35 : 0;
      projectile.shoot(0, rise, 1, 1, 0);
    } else actor.setDeltaMovement(0, 0, .7);
  }

  Observation observe(Ref ref) {
    var actor = entity(ref);
    return new Observation(actor.position(), actor.getDeltaMovement(), EntityPortalState.of(actor).lastCrossing() != null,
        CarryBindings.holderId(actor), actor instanceof ItemEntity item ? PortalItemRotation.rotation(item) : null,
        actor.isAlive(), owner.position());
  }

  static final Vec3 PICKUP_FLOOR = ORANGE.add(-100, 0, 0);

  Ref preparePickup() {
    var floor = new PortalEndpoint(level.dimension(), PICKUP_FLOOR, Vec3.Y_AXIS, Vec3.Z_AXIS, 1, 2);
    for (var pos : PortalSurface.placementFootprint(floor).blocks()) block(pos, Blocks.QUARTZ_BLOCK.defaultBlockState());
    check(registry.apply(owner, gunId, PortalColor.BLUE, floor, PortalixVariant.STANDARD, () -> true),
        "Could not place the distant pickup portal");
    check(owner.teleportTo(level, ORANGE.x, ORANGE.y - 1, ORANGE.z - .65, Set.of(), 0, 0, true),
        "Could not position the player for portal pickup");
    return spawn(Kind.ITEM, PICKUP_FLOOR.add(0, .35, 0));
  }

  static final Vec3 FAR_FLOOR = new Vec3(151.5, 100, 505);

  void viewPlayer(boolean floor) {
    if (!floor) owner.setGameMode(GameType.SURVIVAL);
    owner.teleportTo(level, OBSERVER.x, OBSERVER.y, OBSERVER.z, Set.of(), 0, floor ? 28 : 0, true);
    for (PortalColor color : PortalColor.values()) {
      boolean front = color == PortalColor.BLUE;
      Vec3 center = floor ? (front ? new Vec3(152.5, 100, 501.6) : FAR_FLOOR)
          : new Vec3(152.5, 101, front ? 505 : 498);
      var endpoint = new PortalEndpoint(level.dimension(), center,
          floor ? Vec3.Y_AXIS : Vec3.Z_AXIS.scale(front ? -1 : 1), floor ? Vec3.Z_AXIS : Vec3.Y_AXIS, 1, 2);
      for (BlockPos pos : PortalSurface.placementFootprint(endpoint).blocks())
        block(pos, floor ? Blocks.QUARTZ_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState());
      check(registry.apply(owner, gunId, color, endpoint, PortalixVariant.STANDARD, () -> true),
          "Could not set up player views");
    }
  }

  void clearPortals() { registry.clear(gunId); }

  void remove(Ref ref) {
    var actor = actors.stream().filter(owned -> owned.getId() == ref.id()
        && owned.getUUID().equals(ref.uuid())).findFirst()
        .orElseThrow(() -> new AssertionError("Entity scene does not own actor: " + ref));
    actor.discard();
  }

  @Override public void close() {
    if (closed) return;
    closed = true;
    CarryBindings.unbindOwner(level, owner.getId());
    registry.clear(gunId);
    actors.forEach(Entity::discard);
    for (var entry : blocks.entrySet())
      level.setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    owner.setGameMode(gameMode);
    for (int slot = 0; slot < inventory.size(); slot++) owner.getInventory().setItem(slot, inventory.get(slot));
    owner.teleportTo(level, playerPosition.x, playerPosition.y, playerPosition.z, Set.of(), yaw, pitch, true);
    owner.setDeltaMovement(playerVelocity);
  }
}
