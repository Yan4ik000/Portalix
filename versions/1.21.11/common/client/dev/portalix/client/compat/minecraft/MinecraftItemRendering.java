package dev.portalix.client.compat.minecraft;

import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class MinecraftItemRendering {
  private MinecraftItemRendering() {}

  public static boolean hasBlending(RenderType pass) {
    return pass.pipeline().getBlendFunction().isPresent();
  }

  public static boolean hasFixedBounds(ItemModel model) {
    return model.getClass() == BlockModelWrapper.class;
  }
}
