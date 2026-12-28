package dev.portalix.client.carry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.client.portal.entity.PortalEntityClipping;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class CarriedBlockRenderState extends EntityRenderState {
  Part[] parts;
  Matrix4f turn;

  void extract(CarriedBlock entity, float partial) {
    turn = CarriedBlockHandoff.turn(entity, partial);
    parts = new Part[entity.state().isAir() ? 0 : entity.parts()];
    var light = new CarriedBlockLight.Frame(entity, new Vec3(x, y, z), null, turn, null);
    for (int i = 0; i < parts.length; i++) parts[i] = new Part(entity, i, light, partial);
  }

  public void extractProjection(CarriedBlock entity, PortalEntitySlice slice, Quaternionf orientation) {
    if (slice.portal() == null && slice.frame().isEmpty() && orientation == null) return;
    var origin = PortalBodyPose.origin(new Vec3(x, y, z), boundingBoxHeight, orientation);
    var rotation = slice.rotation();
    if (orientation != null) rotation.mul(orientation);
    var light = new CarriedBlockLight.Frame(entity, slice.position(origin), rotation, turn, slice);
    for (var part : parts) if (slice.includesPart(part.index)) part.project(entity, slice, light);
  }

  public void matchTerrain(List<BlockEntityRenderState> terrain) {
    // Block entities were extracted earlier. Terrain meshes can change before submission.
    for (var part : parts) {
      if (part.detail == null) continue;
      part.detailVisible = part.cell == null ? part.visible.getAsBoolean()
          : terrain.stream().noneMatch(state -> state.blockPos.equals(part.cell));
    }
  }

  boolean pairedChest() {
    return parts.length == 2 && parts[0].detail instanceof ChestRenderState left && left.type == ChestType.LEFT
        && parts[1].detail instanceof ChestRenderState right && right.type == ChestType.RIGHT;
  }

  static final class DoubleChest {
    private final DoubleChestMesh mesh;

    DoubleChest(EntityRendererProvider.Context context) {
      mesh = new DoubleChestMesh(context);
    }

    void submit(Part part, ChestRenderState chest, float yaw, PoseStack poses,
        SubmitNodeCollector collector, RenderType type, TextureAtlasSprite sprite) {
      poses.mulPose(new Matrix4f().rotationY((float) Math.toRadians(-yaw)));
      int light = chest.lightCoords;
      float openness = chest.open;
      collector.submitCustomGeometry(poses, type,
          (pose, buffer) -> mesh.draw(part.index, pose, sprite.wrap(buffer), light, openness));
    }
  }

  static final class Part {
    final int index;
    final BooleanSupplier visible;
    final BlockPos cell;
    boolean detailVisible;
    final Vec3 offset;
    final BlockEntityRenderState detail;
    private final MovingBlockRenderState model;
    private record Projection(MovingBlockRenderState model, int detailLight) {}
    private Map<PortalEntitySlice, Projection> projections;

    Part(CarriedBlock entity, int index, CarriedBlockLight.Frame light, float partial) {
      this.index = index;
      visible = CarriedBlockHandoff.visibility(entity, index);
      cell = CarriedBlockHandoff.gridCell(entity, index);
      offset = CarriedBlockHandoff.offset(entity, index);
      var state = CarriedBlockHandoff.state(entity, index);
      model = state.getRenderShape() == RenderShape.MODEL
          ? new Model(entity, index, light.model(index))
          : null;
      detail = extractDetail(entity, partial, light);
      detailVisible = detail != null && visible.getAsBoolean();
    }

    private BlockEntityRenderState extractDetail(CarriedBlock entity, float partial, CarriedBlockLight.Frame light) {
      var state = CarriedBlockHandoff.state(entity, index);
      var center = light.center(index);
      // ShelfRenderer seeds item variants with the cell, while compass targets
      // use the actual position of the moving item owner.
      var view = state.getBlock() instanceof ShelfBlock
          ? new ShelfBlockEntity(CarriedBlockHandoff.modelCell(entity, index), state) {
            @Override public Vec3 position() { return center; }
          }
          : CarriedBlockHandoff.view(entity, BlockPos.containing(center), state);
      if (view == null) return null;
      var client = Minecraft.getInstance();
      var renderer = client.getBlockEntityRenderDispatcher().getRenderer(view);
      if (renderer == null) return null;
      entity.applyDisplay(view);
      view.setLevel(entity.level());
      var result = renderer.createRenderState();
      var camera = MinecraftCamera.position(MinecraftRenderAccess.camera(client));
      renderer.extractRenderState(view, result, partial, camera, null);
      if (result instanceof ChestRenderState chest) chest.open = CarriedBlockHandoff.openness(entity, partial);
      result.lightCoords = light.detail(index);
      return result;
    }

    void project(CarriedBlock entity, PortalEntitySlice slice, CarriedBlockLight.Frame light) {
      int packed = detail == null ? 0 : light.detail(index);
      if (projections == null) projections = new IdentityHashMap<>();
      projections.put(slice, new Projection(model == null ? null : new Model(entity, index, light.model(index)), packed));
    }

    boolean inSlice() {
      var slice = PortalEntityClipping.slice();
      return slice == null || slice.includesPart(index);
    }

    MovingBlockRenderState projectedModel() {
      var projection = projections == null ? null : projections.get(PortalEntityClipping.slice());
      if (projection == null) return model;
      if (detail != null) detail.lightCoords = projection.detailLight();
      return projection.model();
    }
  }

  private static final class Model extends MovingBlockRenderState {
    private final CarriedBlockLight light;
    private final CarriedBlockTint tint;

    Model(CarriedBlock entity, int index, CarriedBlockLight light) {
      this.light = light;
      tint = CarriedBlockTint.of(entity);
      randomSeedPos = light.base;
      blockPos = light.base;
      blockState = CarriedBlockHandoff.state(entity, index);
      CarriedBlockRenderer.environment(this, (ClientLevel) entity.level());
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
      return light.brightness(layer, pos);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
      return tint.color(resolver);
    }
  }
}
