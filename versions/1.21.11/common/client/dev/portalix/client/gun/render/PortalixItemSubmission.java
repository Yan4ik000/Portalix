package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.item.ItemDisplayContext;

interface PortalixItemSubmission extends SpecialModelRenderer<PortalixItemRenderer.Argument> {
  @Override
  default void submit(
      PortalixItemRenderer.Argument argument,
      ItemDisplayContext context,
      PoseStack pose,
      SubmitNodeCollector collector,
      int light,
      int overlay,
      boolean foil,
      int outline) {
    PortalixItemRenderer.submitModel(argument, context, pose, collector, light);
  }
}
