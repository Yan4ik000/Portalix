package dev.portalix.client.compat.minecraft;

import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class MinecraftItemRendering {
  private MinecraftItemRendering() {}

  public static boolean hasBlending(RenderType pass) {
    return pass.hasBlending();
  }

  public static boolean hasFixedBounds(ItemModel model) {
    return model.getClass() == CuboidItemModelWrapper.class;
  }
}
