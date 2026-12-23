package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;

interface PortalGunItemSubmission extends SpecialModelRenderer<PortalGunItemRenderer.Argument> {
  @Override
  default void submit(
      PortalGunItemRenderer.Argument argument,
      PoseStack pose,
      SubmitNodeCollector collector,
      int light,
      int overlay,
      boolean foil,
      int outline) {
    PortalGunItemRenderer.submitModel(argument, argument.context(), pose, collector, light);
  }
}
