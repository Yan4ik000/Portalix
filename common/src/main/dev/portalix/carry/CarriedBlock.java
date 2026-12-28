package dev.portalix.carry;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.portalix.PortalixMod;
import dev.portalix.api.CarryPermission;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.compat.minecraft.Vectors;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.carry.CarryBlockPayload;
import dev.portalix.platform.RegistryPlatform;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import dev.portalix.server.EntityObservers;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CarriedBlock extends CarriedBlockEntity {
  // Leave room for the contact epsilon on both sides of a one-block passage.
  static final float WIDTH = .999999F;
  private static final EntityDataAccessor<BlockState> STATE =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.BLOCK_STATE);
  private static final EntityDataAccessor<BlockState> SECOND =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.BLOCK_STATE);
  private static final EntityDataAccessor<Integer> TURNS =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.INT);
  private static final EntityDataAccessor<Integer> PORTAL_TURNS =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.INT);
  private static final EntityDataAccessor<BlockPos> ORIGIN =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.BLOCK_POS);
  private static final EntityDataAccessor<String> BIOME =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.STRING);
  private static final EntityDataAccessor<Optional<BlockPos>> LANDING =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
  private static final EntityDataAccessor<Long> BELL_END =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.LONG);
  private static final EntityDataAccessor<Direction> BELL_DIRECTION =
      SynchedEntityData.defineId(CarriedBlock.class, EntityDataSerializers.DIRECTION);
  public static final Supplier<EntityType<CarriedBlock>> TYPE = RegistryPlatform.INSTANCE.register(
      Registries.ENTITY_TYPE, PortalixMod.id("carried_block"), CarriedBlockEntity::createType);

  private UUID owner;
  int activationDelay = -1;
  private @Nullable BlockTurn turn;
  private CarriedBlockData[] data;
  private @Nullable Tag unreadableCargo;
  private int slideTicks;

  public static void initialize() {}

  CarriedBlock(EntityType<CarriedBlock> type, Level level) {
    super(type, level);
  }

  public static @Nullable CarriedBlock prepare(ServerPlayer player, BlockPos pos) {
    var level = ServerLevels.of(player);
    var state = level.getBlockState(pos);
    if (!CarryBlockRules.canGrab(player, level, pos, state)) return null;
    // The lower half, foot or left chest is always the anchor cell, regardless of the hit.
    if (!CarryBlockRules.primary(state)) {
      pos = pos.relative(CarryBlockRules.partner(state));
      state = level.getBlockState(pos);
    }
    var block = new CarriedBlock(TYPE.get(), level);
    block.owner = player.getUUID();
    block.entityData.set(STATE, state);
    var direction = CarryBlockRules.partner(state);
    if (direction != null) block.entityData.set(SECOND, level.getBlockState(pos.relative(direction)));
    block.data = new CarriedBlockData[block.parts()];
    for (int i = 0; i < block.parts(); i++) {
      var part = CarriedBlockData.capture(level, block.cell(pos, i), block.state(i));
      if (part == null) return null;
      block.data[i] = part;
    }
    block.entityData.set(ORIGIN, pos.immutable());
    block.entityData.set(BIOME, biomeName(level.getBiome(pos).unwrapKey().orElse(Biomes.PLAINS)));
    block.setPos(block.feet(pos));
    var entity = level.getBlockEntity(pos);
    block.syncDisplay(level, entity);
    if (entity instanceof BellBlockEntity bell && bell.shaking && bell.clickDirection != null) {
      block.entityData.set(BELL_END, level.getGameTime() + 50 - bell.ticks);
      block.entityData.set(BELL_DIRECTION, bell.clickDirection);
    }
    block.setOldPosAndRot();
    return block;
  }

  public boolean lift(ServerPlayer player) {
    var level = ServerLevels.of(player);
    // Joining can be vetoed by the loader. Keep the source intact until the entity is tracked.
    if (!level.addFreshEntity(this)) return false;
    if (isRemoved() || !CarryBlockRules.canGrab(player, level, origin(), state())
        || !CarriedBlockData.remove(level, this, data, player)) {
      discard();
      return false;
    }
    sendBlockUpdates(level, origin(), false);
    return true;
  }

  private void sendBlockUpdates(ServerLevel level, BlockPos base, boolean placing) {
    var observers = EntityObservers.tracking(this);
    // Power, fluids and neighbors may change the landing model before either section is rebuilt.
    var change = new CarryBlockPayload(getId(), getUUID(), base,
        placing ? Block.getId(level.getBlockState(base)) : -1,
        placing && parts() == 2 ? Block.getId(level.getBlockState(cell(base, 1))) : -1);
    for (var player : observers) {
      if (ModNetworking.canPlayerReceive(player, CarryBlockPayload.TYPE))
        ModNetworking.sendToPlayer(player, change);
    }
    // The chunk's batched changes may arrive after the corresponding entity removal.
    for (int i = 0; i < parts(); i++) {
      var pos = cell(base, i);
      var update = new ClientboundBlockUpdatePacket(level, pos);
      var entity = level.getBlockEntity(pos);
      var details = entity == null ? null : entity.getUpdatePacket();
      for (var player : observers) {
        player.connection.send(update);
        if (details != null) player.connection.send(details);
      }
    }
  }

  @Override
  protected void defineSynchedData(SynchedEntityData.Builder builder) {
    builder.define(STATE, Blocks.AIR.defaultBlockState());
    builder.define(SECOND, Blocks.AIR.defaultBlockState());
    builder.define(TURNS, 0);
    builder.define(PORTAL_TURNS, 0);
    defineDisplay(builder);
    builder.define(ORIGIN, BlockPos.ZERO);
    builder.define(BIOME, biomeName(Biomes.PLAINS));
    builder.define(LANDING, Optional.empty());
    builder.define(BELL_END, 0L);
    builder.define(BELL_DIRECTION, Direction.NORTH);
  }

  public int bellTicks() {
    long remaining = entityData.get(BELL_END) - level().getGameTime();
    return remaining <= 0 ? -1 : (int) Math.max(0, 50 - remaining);
  }

  public @Nullable Direction bellDirection() {
    return bellTicks() < 0 ? null : BlockTurn.rotation(turns() + portalTurns()).rotate(entityData.get(BELL_DIRECTION));
  }

  public BlockState state() {
    return state(0);
  }

  public int parts() {
    return entityData.get(SECOND).isAir() ? 1 : 2;
  }

  public BlockState state(int part) {
    var original = originState(part);
    int steps = turns() + portalTurns();
    return (steps & 3) == 0 ? original : original.rotate(BlockTurn.rotation(steps));
  }

  public BlockState originState(int part) {
    return entityData.get(part == 0 ? STATE : SECOND);
  }

  public int turns() {
    return entityData.get(TURNS);
  }

  public int portalTurns() {
    return entityData.get(PORTAL_TURNS);
  }

  public void beginTurnTracking(float yaw) {
    turn = BlockTurn.directional(state()) ? new BlockTurn(yaw) : null;
  }

  public AABB exitHull(AABB hull, PortalLink link) {
    return hull.getXsize() != hull.getZsize() && (portalSteps(link) & 1) != 0 ? BlockTurn.swapAxes(hull) : hull;
  }

  public int portalSteps(PortalLink link) {
    return BlockTurn.directional(state()) ? BlockTurn.portalSteps(link) : 0;
  }

  public void crossPortal(Crossing crossing) {
    int steps = portalSteps(crossing.link());
    if (steps != 0) entityData.set(PORTAL_TURNS, (portalTurns() + steps) & 3);
  }

  public void rebaseYaw(float delta) {
    if (turn != null) turn.rebase(delta);
  }

  public void followYaw(float yaw) {
    if (turn != null) entityData.set(TURNS, turn.advance(yaw, turns(), steps -> BlockTurn.clear(this, steps)));
  }

  public BlockPos originCell(int part) {
    return cell(origin(), originState(0), part);
  }

  public BlockPos cell(BlockPos base, int part) {
    return cell(base, state(), part);
  }

  public BlockPos cell(BlockPos base, BlockState anchor, int part) {
    return part == 0 ? base : base.relative(CarryBlockRules.partner(anchor));
  }

  public BlockState landingAnchor(BlockState anchor) {
    // A neighbor update may already have removed or replaced one half on landing.
    // Its final state is still drawn, but only a surviving anchor defines the pair's layout.
    if (parts() == 1) return anchor;
    return anchor.is(originState(0).getBlock()) && CarryBlockRules.primary(anchor)
        && CarryBlockRules.partner(anchor) != null ? anchor : state();
  }

  public Vec3 partOffset(int part) {
    return partOffset(state(), part);
  }

  public Vec3 partOffset(BlockState anchor, int part) {
    if (parts() == 1) return Vec3.ZERO;
    var axis = CarryBlockRules.partner(anchor);
    if (axis == Direction.UP) {
      // The panel sits on the edge of its cell, including when swung open.
      var center = partBounds(anchor).getCenter();
      return new Vec3(.5 - center.x, part, .5 - center.z);
    }
    return Vectors.unit(axis).scale(part - .5);
  }

  private static AABB partBounds(BlockState anchor) {
    return anchor.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
  }

  public Vec3 feet(BlockPos base) {
    return Vec3.atBottomCenterOf(base).subtract(partOffset(0));
  }

  public static AABB modelBounds(AABB hull) {
    double margin = (1.0 - WIDTH) / 2;
    return hull.inflate(margin, 0, margin);
  }

  @Override
  public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
    super.onSyncedDataUpdated(key);
    if (key == STATE || key == SECOND) refreshDimensions();
    if (key == TURNS || key == PORTAL_TURNS) reapplyPosition();
  }

  @Override
  public EntityDimensions getDimensions(Pose pose) {
    var size = super.getDimensions(pose);
    if (parts() == 1) {
      var shape = state().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
      if (shape.isEmpty()) return size;
      return size.scale(1, (float) Math.min(1, shape.bounds().maxY));
    }
    return size.scale(1, CarryBlockRules.partner(state()) == Direction.UP ? 2 : (float) partBounds(state()).maxY);
  }

  @Override
  AABB extend(AABB box) {
    if (entityData == null || parts() == 1) return box;
    var offset = partOffset(0);
    if (CarryBlockRules.partner(state()) == Direction.UP)
      return box.deflate(Math.abs(offset.x), 0, Math.abs(offset.z));
    return box.inflate(Math.abs(offset.x), 0, Math.abs(offset.z));
  }

  public BlockPos origin() {
    return entityData.get(ORIGIN);
  }

  public ResourceKey<Biome> originBiome() {
    return biomeKey(entityData.get(BIOME));
  }

  public @Nullable BlockPos landing() {
    return entityData.get(LANDING).orElse(null);
  }

  public boolean canTakeOver() {
    return unreadableCargo == null;
  }

  public void takeOver(ServerPlayer player) {
    owner = player.getUUID();
    cancelSlide();
  }

  @Override
  public boolean canCollideWith(Entity other) {
    return other instanceof CarriedBlock ? !noPhysics && !other.noPhysics : super.canCollideWith(other);
  }

  @Override
  public boolean isAttackable() {
    return false;
  }

  @Override
  public boolean canUsePortal(boolean ignorePassenger) {
    return false;
  }

  @Override
  public double getDefaultGravity() {
    return Attributes.GRAVITY.value().getDefaultValue();
  }

  @Override
  public void tick() {
    if (unreadableCargo != null) return;
    super.tick();
    if (!(level() instanceof ServerLevel level) || isRemoved()) return;
    if (data == null || state().isAir()) {
      discard();
      return;
    }
    if (CarryBindings.holderId(this) >= 0) return;
    var target = landing();
    if (target != null) {
      slide(level, target);
      return;
    }
    applyGravity();
    move(MoverType.SELF, getDeltaMovement());
    applyBlockEffects();
    if (isRemoved()) return;
    setDeltaMovement(getDeltaMovement().scale(.98));
    if (!onGround()) return;
    setDeltaMovement(Vec3.ZERO);
    // A disconnected owner cannot authorize a placement. Keep the saved cargo
    // intact until the owner returns or another player picks the block up.
    var player = builder(level);
    if (player == null) return;
    var cell = BlockLanding.nearest(this, level, player);
    if (cell == null) {
      drop(level, player);
      return;
    }
    entityData.set(LANDING, Optional.of(cell));
  }

  private @Nullable ServerPlayer builder(ServerLevel level) {
    var player = level.getServer().getPlayerList().getPlayer(owner);
    return player != null && player.level() == level && player.isAlive()
        && !player.isSpectator() && player.mayBuild() ? player : null;
  }

  private void cancelSlide() {
    entityData.set(LANDING, Optional.empty());
    slideTicks = 0;
    setDeltaMovement(Vec3.ZERO);
  }

  private void slide(ServerLevel level, BlockPos target) {
    var destination = feet(target);
    var player = builder(level);
    if (player == null || !BlockLanding.canPlace(this, level, target)
        || !BlockLanding.clearPath(this, destination.subtract(position()))) {
      // The support can disappear or another object can occupy the cell during the slide.
      cancelSlide();
      return;
    }
    if (slideTicks < BlockLanding.SLIDE_TICKS) {
      // A piston may have shifted the block since the last checked sweep.
      double start = BlockLanding.slideProgress(slideTicks);
      double end = BlockLanding.slideProgress(++slideTicks);
      var next = position().lerp(destination, (end - start) / (1 - start));
      var delta = next.subtract(position());
      // The entire remaining sweep is clear. Entity.move on 1.21.1 discards
      // sub-pixel steps, which would restart a nearly centered slide forever.
      setPos(next);
      setDeltaMovement(slideTicks < BlockLanding.SLIDE_TICKS ? delta : Vec3.ZERO);
      return;
    }
    if (!BlockLanding.mayModify(this, player, level, target)
        || !CarryPermission.EVENT.invoker().allow(player, this, CarryPermission.Operation.PLACE, position())
        || isRemoved()
        || !CarriedBlockData.place(level, this, target, data, player)) {
      drop(level, player);
      return;
    }
    if (!level.getBlockState(target).isAir()) sendBlockUpdates(level, target, true);
    discard();
  }

  private void drop(ServerLevel level, ServerPlayer player) {
    if (isRemoved()) return;
    var cells = new BlockPos[parts()];
    var contents = new BlockEntity[parts()];
    // Recover both inventories before relinquishing the only saved copy of either.
    for (int i = 0; i < cells.length; i++) {
      cells[i] = BlockLanding.dropCell(this, level, i);
      if (cells[i] == null) {
        cancelSlide();
        return;
      }
      if (state(i).hasBlockEntity()) {
        contents[i] = data[i].restore(level, cells[i], state(i));
        if (contents[i] == null) {
          retainCargo();
          return;
        }
      }
    }
    discard();
    for (int i = 0; i < cells.length; i++)
      CarriedBlockData.drop(level, player, cells[i], state(i), contents[i]);
  }

  // The inventory is server-only. Saving during a hold or a slide resumes with free fall.
  record SecondPart(BlockState state, CompoundTag data) {
    static final Codec<SecondPart> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BlockState.CODEC.fieldOf("State").forGetter(SecondPart::state),
        CompoundTag.CODEC.fieldOf("BlockEntity").forGetter(SecondPart::data)
    ).apply(instance, SecondPart::new));
  }

  record Contents(BlockState state, BlockPos origin, ResourceKey<Biome> biome, UUID owner, CompoundTag data,
      Optional<SecondPart> second, int activationDelay, int version) {
    static final Codec<Contents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BlockState.CODEC.fieldOf("State").forGetter(Contents::state),
        BlockPos.CODEC.fieldOf("Origin").forGetter(Contents::origin),
        ResourceKey.codec(Registries.BIOME).fieldOf("Biome").forGetter(Contents::biome),
        UUIDUtil.CODEC.fieldOf("Owner").forGetter(Contents::owner),
        CompoundTag.CODEC.fieldOf("BlockEntity").forGetter(Contents::data),
        SecondPart.CODEC.optionalFieldOf("Second").forGetter(Contents::second),
        Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("ActivationDelay", -1).forGetter(Contents::activationDelay),
        Codec.INT.optionalFieldOf("DataVersion", -1).forGetter(Contents::version)
    ).apply(instance, Contents::new));
  }

  @Nullable Contents contents() {
    if (data == null) return null;
    return new Contents(state(), origin(), originBiome(), owner, data[0].save(),
        parts() == 1 ? Optional.empty() : Optional.of(new SecondPart(state(1), data[1].save())),
        activationDelay, CarriedBlockAccess.dataVersion());
  }

  @Override
  @Nullable Tag saveContents() {
    if (unreadableCargo != null) return unreadableCargo.copy();
    var contents = contents();
    return contents == null ? null : Contents.CODEC.encodeStart(NbtOps.INSTANCE, contents).getOrThrow();
  }

  @Override
  void readContents(Tag input) {
    var contents = CarriedBlockStorage.decode(input);
    if (contents.isEmpty() || !restore(contents.get())) retainCargo(input);
  }

  private void retainCargo() {
    retainCargo(saveContents());
  }

  private void retainCargo(Tag input) {
    // Keep the original payload for a later load with the missing registry entries restored.
    unreadableCargo = input.copy();
    data = null;
    entityData.set(SECOND, Blocks.AIR.defaultBlockState());
    entityData.set(STATE, Blocks.AIR.defaultBlockState());
    blocksBuilding = false;
    noPhysics = true;
    cancelSlide();
    LogUtils.getLogger().error("Cannot restore carried block {} at {}. Preserving its original Contents.",
        getUUID(), blockPosition());
  }

  boolean restore(Contents contents) {
    if (!(level() instanceof ServerLevel level) || contents.state().isAir()) return false;
    var direction = CarryBlockRules.partner(contents.state());
    if ((direction != null) != contents.second().isPresent() || !CarryBlockRules.primary(contents.state())) return false;
    if (contents.second().isPresent() && !CarryBlockRules.isPartner(contents.state(), contents.second().get().state()))
      return false;
    var restored = new CarriedBlockData[contents.second().isPresent() ? 2 : 1];
    for (int i = 0; i < restored.length; i++) {
      var state = i == 0 ? contents.state() : contents.second().orElseThrow().state();
      var tag = i == 0 ? contents.data() : contents.second().orElseThrow().data();
      var pos = i == 0 ? contents.origin() : contents.origin().relative(direction);
      restored[i] = CarriedBlockData.load(level, pos, state, tag, contents.version());
      if (restored[i] == null) return false;
    }
    unreadableCargo = null;
    blocksBuilding = true;
    noPhysics = false;
    data = restored;
    entityData.set(STATE, contents.state());
    entityData.set(SECOND, contents.second().map(SecondPart::state).orElse(Blocks.AIR.defaultBlockState()));
    entityData.set(ORIGIN, contents.origin());
    entityData.set(BIOME, biomeName(contents.biome()));
    owner = contents.owner();
    activationDelay = contents.activationDelay();
    if (state().hasBlockEntity()) syncDisplay(level, data[0].restore(level, origin(), state()));
    return true;
  }
}
