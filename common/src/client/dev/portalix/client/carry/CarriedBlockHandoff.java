package dev.portalix.client.carry;

import com.google.common.collect.MapMaker;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.TerrainIntegration;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.network.carry.CarryBlockPayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class CarriedBlockHandoff {
  public interface Access {
    CarriedBlockHandoff portalix$blockHandoff();
  }

  private static final BooleanSupplier VISIBLE = () -> true;
  private static final BooleanSupplier HIDDEN = () -> false;
  private final Map<CarriedBlock, Transition> blocks = new IdentityHashMap<>();
  // A section can keep a removed block entity until its replacement mesh is published.
  // Match that exact instance, never a new chest placed back in the same cell.
  private final Set<BlockEntity> lifted = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

  private static final class Part {
    final BlockPos cell;
    final BlockState state;
    final Vec3 offset;
    final BooleanSupplier pending;
    BooleanSupplier visible;

    Part(BlockPos cell, BlockState state, Vec3 offset, BooleanSupplier pending, BooleanSupplier visible) {
      this.cell = cell;
      this.state = state;
      this.offset = offset;
      this.pending = pending;
      this.visible = visible;
    }

    boolean visibleInFlight() {
      // An off-screen section may not rebuild until the observer looks back.
      // Check all views together: the old cell can be visible through another portal.
      return visible.getAsBoolean() || !PortalSceneManager.cellInView(cell);
    }
  }

  private static final class Transition {
    Part[] parts;
    Vec3 center;
    boolean placing;
    boolean discarded;
    BlockEntity animation;
    ChestLidController lid;
    boolean initialized;
    int turns;
    float correction;
    float turnStart;

    float turnOffset(CarriedBlock block, float partial) {
      float now = block.tickCount + partial;
      float t = Math.clamp((now - turnStart) / 4, 0, 1);
      float offset = correction * (1 - t * t * (3 - 2 * t));
      if (!initialized) {
        // Tracking can start after any number of turns.
        initialized = true;
        turns = block.turns();
      } else if (turns != block.turns()) {
        int delta = (block.turns() - turns) % 4;
        if (Math.abs(delta) == 3) delta = -Integer.signum(delta);
        correction = offset + delta * 90;
        turns = block.turns();
        turnStart = now;
        return correction;
      }
      return offset;
    }

    boolean waitingForTerrain(CarriedBlock block) {
      if (!placing) return false;
      for (var part : parts) {
        if (block.level().hasChunkAt(part.cell) && block.level().getBlockState(part.cell).is(part.state.getBlock())
            && part.visible.getAsBoolean()) return true;
      }
      return false;
    }

    boolean lifting(CarriedBlock block) {
      if (parts == null || placing) return false;
      boolean pending = false;
      for (var part : parts) {
        if (!part.pending.getAsBoolean()) continue;
        if (center != null && block.getBoundingBox().intersects(new AABB(part.cell))) return true;
        pending = true;
      }
      // Release the pose once. Keep watching stale meshes even after the block
      // has left the source, without snapping it back if it crosses that cell again.
      center = null;
      if (!pending) parts = null;
      return false;
    }
  }

  public static CarriedBlockHandoff of(ClientLevel level) {
    return ((Access) level).portalix$blockHandoff();
  }

  public boolean lifted(BlockEntity entity) {
    return lifted.contains(entity);
  }

  private static Transition transition(CarriedBlock block) {
    return of((ClientLevel) block.level()).blocks.get(block);
  }

  public static boolean ready(CarriedBlock block) {
    var entry = transition(block);
    return entry == null || !entry.lifting(block);
  }

  public static @Nullable Vec3 gridCenter(CarriedBlock block) {
    var entry = transition(block);
    return entry != null && (entry.placing || entry.lifting(block)) ? entry.center : null;
  }

  static @Nullable Matrix4f turn(CarriedBlock block, float partial) {
    var entry = transition(block);
    if (entry == null || block.state().isAir() || entry.placing || entry.lifting(block)) return null;
    // Clearance is checked when the turn starts. Moving closer to a wall
    // afterwards must not cut the remaining animation short.
    float offset = entry.turnOffset(block, partial);
    return offset == 0 ? null : new Matrix4f().rotationY((float) Math.toRadians(offset));
  }

  private static @Nullable Part gridPart(CarriedBlock block, int index) {
    var entry = transition(block);
    return entry == null || entry.center == null ? null : entry.parts[index];
  }

  static BlockState state(CarriedBlock block, int index) {
    var part = gridPart(block, index);
    return part == null ? block.state(index) : part.state;
  }

  static Vec3 offset(CarriedBlock block, int index) {
    var part = gridPart(block, index);
    return part == null ? block.partOffset(index) : part.offset;
  }

  public static Vec3 partAxis(CarriedBlock block, float partial) {
    var rotation = turn(block, partial);
    var axis = offset(block, 1).subtract(offset(block, 0));
    if (rotation == null) return axis;
    var rotated = rotation.transformDirection(axis.toVector3f());
    return new Vec3(rotated.x, rotated.y, rotated.z);
  }

  static @Nullable BlockPos gridCell(CarriedBlock block, int index) {
    var part = gridPart(block, index);
    return part == null || part.visible == HIDDEN ? null : part.cell;
  }

  static BlockPos modelCell(CarriedBlock block, int index) {
    var part = gridPart(block, index);
    return part == null ? block.originCell(index) : part.cell;
  }

  static BooleanSupplier visibility(CarriedBlock block, int index) {
    var entry = transition(block);
    if (entry == null || entry.parts == null) return VISIBLE;
    var part = entry.parts[index];
    return entry.center == null ? part::visibleInFlight : part.visible;
  }

  static float openness(CarriedBlock block, float partial) {
    var entry = transition(block);
    return entry == null || entry.lid == null ? 0 : entry.lid.getOpenness(partial);
  }

  static @Nullable BlockEntity view(CarriedBlock block, BlockPos pos, BlockState state) {
    if (!(state.getBlock() instanceof EntityBlock factory)) return null;
    var entry = transition(block);
    if (entry == null || !state.is(Blocks.ENCHANTING_TABLE)) {
      var view = factory.newBlockEntity(pos, state);
      if (view instanceof BellBlockEntity bell) CarriedBlockAnimation.swing(block, bell);
      if (view instanceof ChestBlockEntity chest && entry != null && entry.lid != null)
        CarriedBlockAnimation.copyLid(entry.lid, CarriedBlockAnimation.lid(chest));
      return view;
    }
    if (entry.animation == null || entry.animation.getBlockState() != state) {
      var next = factory.newBlockEntity(pos, state);
      CarriedBlockAnimation.copy(entry.animation, next);
      entry.animation = next;
    }
    return entry.animation;
  }

  public void added(CarriedBlock block) {
    blocks.put(block, new Transition());
  }

  public void receive(ClientLevel level, CarryBlockPayload packet) {
    if (!(level.getEntity(packet.entityId()) instanceof CarriedBlock block)
        || !block.getUUID().equals(packet.entityUuid())) return;
    var entry = blocks.get(block);
    if (entry == null) return;
    entry.placing = packet.placing();
    entry.parts = new Part[block.parts()];
    // Tracking data for the last turn can arrive after the grid update.
    var anchor = entry.placing ? block.landingAnchor(packet.state(0)) : block.originState(0);
    entry.center = Vec3.atBottomCenterOf(packet.base()).subtract(block.partOffset(anchor, 0))
        .add(0, block.getBbHeight() * .5, 0);
    entry.turnOffset(block, PortalixClient.partialTick());
    for (int i = 0; i < entry.parts.length; i++) {
      var pos = block.cell(packet.base(), anchor, i);
      var state = entry.placing ? packet.state(i) : block.originState(i);
      boolean independent = !entry.placing && state.getRenderShape() != RenderShape.MODEL;
      var pending = independent || state.isAir() ? HIDDEN : currentMesh(pos, entry.placing);
      BooleanSupplier visible = pending;
      if (!entry.placing) {
        var source = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        if (independent && source != null) lifted.add(source);
        if (state.is(Blocks.ENCHANTING_TABLE))
          CarriedBlockAnimation.copy(source, view(block, pos, state));
        if (source instanceof ChestBlockEntity chest) {
          var lid = CarriedBlockAnimation.lid(chest);
          if (entry.lid == null || lid.getOpenness(1) > entry.lid.getOpenness(1)) {
            entry.lid = new ChestLidController();
            CarriedBlockAnimation.copyLid(lid, entry.lid);
          }
        }
        var previous = pendingPlacement(pos);
        if (previous != null) {
          // A placement may never reach the terrain, or it may appear for one
          // build before the new pickup. Cover only the frames without it.
          previous.visible = HIDDEN;
          visible = () -> previous.pending.getAsBoolean() || !pending.getAsBoolean();
        } else visible = () -> !pending.getAsBoolean();
      }
      entry.parts[i] = new Part(pos, state, block.partOffset(anchor, i), pending, visible);
    }
  }

  private @Nullable Part pendingPlacement(BlockPos pos) {
    for (var other : blocks.values()) {
      if (!other.placing) continue;
      for (var part : other.parts) {
        if (part.cell.equals(pos) && part.visible.getAsBoolean()) return part;
      }
    }
    return null;
  }

  public void changed(ClientLevel level, BlockPos pos) {
    if (blocks.isEmpty()) return;
    for (var pair : blocks.entrySet()) {
      var entry = pair.getValue();
      if (!entry.placing) continue;
      for (var part : entry.parts) {
        if (!part.cell.equals(pos) || part.visible == HIDDEN) continue;
        var placed = level.getBlockEntity(pos);
        if (placed instanceof BellBlockEntity bell) {
          CarriedBlockAnimation.swing(pair.getKey(), bell);
        } else if (placed instanceof ChestBlockEntity chest && entry.lid != null) {
          var lid = CarriedBlockAnimation.lid(chest);
          CarriedBlockAnimation.copyLid(entry.lid, lid);
          entry.lid = lid;
        } else if (placed != null && entry.animation != null && placed.getType() == entry.animation.getType()) {
          CarriedBlockAnimation.copy(entry.animation, placed);
          entry.animation = placed;
        }
      }
    }
  }

  private static BooleanSupplier currentMesh(BlockPos pos, boolean placing) {
    var renderer = Minecraft.getInstance().levelRenderer;
    var sodium = TerrainIntegration.INSTANCE;
    return sodium == null ? CarriedBlockMesh.current(renderer, pos, placing) : sodium.meshCurrent(renderer, pos, placing);
  }

  public boolean removing(CarriedBlock block, Entity.RemovalReason reason) {
    var transition = blocks.get(block);
    if (transition != null && reason == Entity.RemovalReason.DISCARDED && transition.waitingForTerrain(block)) {
      // A replacement may be picked up before this frame's terrain has caught up.
      block.noPhysics = true;
      block.blocksBuilding = false;
      transition.discarded = true;
      return true;
    }
    blocks.remove(block);
    return false;
  }

  public void tick(ClientLevel level) {
    if (blocks.isEmpty()) return;
    var finished = new ArrayList<CarriedBlock>();
    blocks.entrySet().removeIf(entry -> {
      var block = entry.getKey();
      var transition = entry.getValue();
      if (block.isRemoved() || level.getEntity(block.getId()) != block) return true;
      if (transition.discarded && !transition.waitingForTerrain(block)) {
        finished.add(block);
        return true;
      }
      if (!transition.placing && !block.state().isAir()) {
        transition.turnOffset(block, 0);
        transition.lifting(block);
        if (transition.lid != null) transition.lid.tickLid();
        if (transition.animation == null && block.state().is(Blocks.ENCHANTING_TABLE))
          view(block, block.blockPosition(), block.state());
        CarriedBlockAnimation.tick(block, transition.animation);
      }
      return false;
    });
    for (var block : finished) level.removeEntity(block.getId(), Entity.RemovalReason.DISCARDED);
  }
}
