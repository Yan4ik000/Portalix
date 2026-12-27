package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.gun.animation.GunAnimator;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.gun.model.GunPose;
import dev.portalix.client.particle.CarryParticleRenderer;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.item.PotatOS;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PortalGunItemRenderer {
  private PortalGunItemRenderer() {}

  @SuppressWarnings("try")
  public static void hand(
      PoseStack pose,
      int light,
      float partial,
      boolean left,
      ItemStack stack) {
    try (var ignored = IrisDrawContext.forItem(stack.getItem()); var collector = new PortalRenderQueue()) {
      var gun = PortalGunIdentity.get(stack);
      var animation = PortalixClient.localAnimation();
      animation.synchronizePortals(
          PortalixClient.portals().activeMask(gun),
          PortalixClient.portals().secondaryActive(gun));
      GunHandRenderer.submit(pose, new ParticleCollector(collector), light, partial, left, stack, animation);
      collector.drawItem();
    }
  }

  @SuppressWarnings("try")
  public static void renderItem(
      ItemStack stack, int playerId, ItemDisplayContext context, PoseStack pose, int light, float groundLift) {
    var variant = PortalGunVariant.of(stack);
    boolean potato = PotatOS.attached(stack);
    try (var ignored = IrisDrawContext.forItem(stack.getItem()); var collector = new PortalRenderQueue()) {
      var model = GunModels.world();
      Matrix4f[] matrices = model.idleMatrices();
      pose.pushPose();
      // Anchor the lowest vertex at the bottom of the bob without cancelling the bob itself.
      float originY = context == ItemDisplayContext.GROUND
          ? model.bounds().groundMinY() + groundLift : .5F;
      pose.translate(-.5F, -originY, -.5F);
      if (context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
          && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
        boolean icon = context == ItemDisplayContext.GUI;
        model.applyPresentation(
            icon ? GunPose.ICON : (context == ItemDisplayContext.GROUND ? GunPose.GROUND : GunPose.ITEM),
            pose, false);
        model.renderer().submit(pose, collector, matrices, light, icon, variant, potato, 0);
      } else {
        GunAnimator animation = PortalixClient.animation(playerId);
        Vector3f grip = model.grip(matrices);
        model.applyPresentation(GunPose.WORLD_HAND, pose, context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        model.alignGrip(pose, grip);
        var indicator = GunGlowRenderer.light(GunMoisture.dryingSince(stack), Minecraft.getInstance().level.getGameTime(),
            variant, animation.hasEnergy(), animation.orange());
        model.renderer().submit(pose, collector, matrices, light, false, variant, potato, indicator.surface());
        var particles = new ParticleCollector(collector);
        GunGlowRenderer.submit(model, matrices, pose, particles, indicator);
        CarryParticleRenderer.world(playerId, model, matrices, pose, particles);
      }

      pose.popPose();
      collector.drawItem();
    }
  }

}
