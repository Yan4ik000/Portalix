package dev.portalix.client.carry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.resources.model.MaterialSet;

public final class CarriedBlockRenderer extends EntityRenderer<CarriedBlock, CarriedBlockRenderState> {
  private final CarriedBlockRenderState.DoubleChest chest;
  private final MaterialSet sprites;

  public CarriedBlockRenderer(EntityRendererProvider.Context context) {
    super(context);
    chest = new CarriedBlockRenderState.DoubleChest(context);
    sprites = context.getMaterials();
  }

  @Override
  public CarriedBlockRenderState createRenderState() {
    return new CarriedBlockRenderState();
  }

  @Override
  public void extractRenderState(CarriedBlock entity, CarriedBlockRenderState state, float partial) {
    super.extractRenderState(entity, state, partial);
    state.extract(entity, partial);
  }

  static void environment(MovingBlockRenderState model, ClientLevel level) {
    model.level = level;
  }

  @Override
  public void submit(CarriedBlockRenderState state, PoseStack poses,
      SubmitNodeCollector collector, CameraRenderState camera) {
    for (var part : state.parts) {
      if (!part.inSlice()) continue;
      boolean visible = part.visible.getAsBoolean();
      if (!visible && !part.detailVisible) continue;
      poses.pushPose();
      if (state.turn != null) poses.mulPose(state.turn);
      var model = part.projectedModel();
      if (part.detailVisible && state.pairedChest() && part.detail instanceof ChestRenderState detail) {
        var sprite = Sheets.chooseMaterial(detail.material, detail.type);
        chest.submit(part, detail, detail.angle, poses, collector,
            sprite.renderType(RenderTypes::entityCutout), sprites.get(sprite));
        poses.popPose();
        continue;
      }
      poses.translate(part.offset.x - .5, part.offset.y, part.offset.z - .5);
      if (visible && model != null) collector.submitMovingBlock(poses, model);
      if (part.detailVisible)
        Minecraft.getInstance().getBlockEntityRenderDispatcher().submit(part.detail, poses, collector, camera);
      poses.popPose();
    }
    super.submit(state, poses, collector, camera);
  }
}
