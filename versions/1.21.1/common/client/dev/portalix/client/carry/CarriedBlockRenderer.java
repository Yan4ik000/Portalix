package dev.portalix.client.carry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.portal.entity.PortalEntityRenderHooks;
import java.time.LocalDate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class CarriedBlockRenderer extends EntityRenderer<CarriedBlock> {
  private final BlockRenderDispatcher dispatcher;
  private final DoubleChestMesh chest;
  private final boolean christmas;
  private final RandomSource random = RandomSource.create();

  public CarriedBlockRenderer(EntityRendererProvider.Context context) {
    super(context);
    dispatcher = context.getBlockRenderDispatcher();
    chest = new DoubleChestMesh(context);
    var date = LocalDate.now();
    christmas = date.getMonthValue() == 12 && date.getDayOfMonth() >= 24 && date.getDayOfMonth() <= 26;
  }

  @Override
  public void render(CarriedBlock entity, float yaw, float partial, PoseStack poses,
      MultiBufferSource buffers, int packedLight) {
    if (entity.state().isAir()) return;
    var projection = PortalEntityRenderHooks.projection(entity);
    var turn = CarriedBlockHandoff.turn(entity, partial);
    var lighting = projection == null
        ? new CarriedBlockLight.Frame(entity, entity.getPosition(partial), null, turn, null)
        : new CarriedBlockLight.Frame(entity, projection.feet(), projection.rotation(), turn, projection.slice());
    var stateAtOrigin = CarriedBlockHandoff.state(entity, 0);
    if (entity.parts() == 2 && stateAtOrigin.getBlock() instanceof ChestBlock block
        && stateAtOrigin.getValue(ChestBlock.TYPE) == ChestType.LEFT
        && CarriedBlockHandoff.state(entity, 1).is(block)
        && CarriedBlockHandoff.state(entity, 1).getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
      poses.pushPose();
      if (turn != null) poses.mulPose(turn);
      poses.mulPose(new Matrix4f().rotationY((float) Math.toRadians(-stateAtOrigin.getValue(ChestBlock.FACING).toYRot())));
      for (int i = 0; i < entity.parts(); i++) {
        if (projection != null && !projection.slice().includesPart(i)) continue;
        if (!CarriedBlockHandoff.visibility(entity, i).getAsBoolean()) continue;
        var state = CarriedBlockHandoff.state(entity, i);
        var view = block.newBlockEntity(BlockPos.containing(lighting.center(i)), state);
        var material = Sheets.chooseMaterial(view, state.getValue(ChestBlock.TYPE), christmas);
        chest.draw(i, poses.last(), material.buffer(buffers, RenderType::entityCutout), lighting.detail(i),
            CarriedBlockHandoff.openness(entity, partial));
      }
      poses.popPose();
      super.render(entity, yaw, partial, poses, buffers, packedLight);
      return;
    }
    for (int i = 0; i < entity.parts(); i++) {
      if (projection != null && !projection.slice().includesPart(i)) continue;
      if (!CarriedBlockHandoff.visibility(entity, i).getAsBoolean()) continue;
      var offset = CarriedBlockHandoff.offset(entity, i);
      var state = CarriedBlockHandoff.state(entity, i);
      poses.pushPose();
      if (turn != null) poses.mulPose(turn);
      poses.translate(offset.x - .5, offset.y, offset.z - .5);
      if (state.getRenderShape() == RenderShape.MODEL) {
        var light = lighting.model(i);
        var view = new ModelView(entity.level(), state, light, CarriedBlockTint.of(entity));
        var buffer = buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(state));
        dispatcher.getModelRenderer().tesselateBlock(
            view, dispatcher.getBlockModel(state), state, light.base, poses, buffer, false,
            random, state.getSeed(light.base), OverlayTexture.NO_OVERLAY);
      }
      var view = CarriedBlockHandoff.view(entity, BlockPos.containing(lighting.center(i)), state);
      if (view != null) {
        var renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(view);
        if (renderer != null) {
          // With a level, these renderers look up the stationary box under the
          // moving model. Their detached defaults face up and south respectively.
          if (view instanceof ShulkerBoxBlockEntity) {
            poses.rotateAround(state.getValue(ShulkerBoxBlock.FACING).getRotation(), .5F, .5F, .5F);
          } else if (view instanceof ChestBlockEntity && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            float angle = state.getValue(ChestBlock.FACING).toYRot();
            poses.rotateAround(new Quaternionf().rotationY((float) Math.toRadians(-angle)), .5F, .5F, .5F);
          } else view.setLevel(entity.level());
          renderer.render(view, partial, poses, buffers, lighting.detail(i), OverlayTexture.NO_OVERLAY);
        }
      }
      poses.popPose();
    }
    super.render(entity, yaw, partial, poses, buffers, packedLight);
  }

  @Override
  public ResourceLocation getTextureLocation(CarriedBlock entity) {
    return TextureAtlas.LOCATION_BLOCKS;
  }

  private record ModelView(Level level, BlockState state, CarriedBlockLight light, CarriedBlockTint tint)
      implements BlockAndTintGetter {
    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
      return light.brightness(layer, pos);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
      return tint.color(resolver);
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
      return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
      return level.getLightEngine();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
      return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
      return pos.equals(light.base) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
      return getBlockState(pos).getFluidState();
    }

    @Override
    public int getHeight() {
      return 1;
    }

    @Override
    public int getMinBuildHeight() {
      return light.base.getY();
    }
  }
}
