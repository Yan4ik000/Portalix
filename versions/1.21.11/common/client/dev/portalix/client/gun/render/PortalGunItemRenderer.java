package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.gun.animation.GunAnimator;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.gun.model.GunPose;
import dev.portalix.client.particle.CarryParticleRenderer;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.item.PotatOS;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class PortalGunItemRenderer implements PortalGunItemSubmission {
  public static final PortalGunItemRenderer INSTANCE = new PortalGunItemRenderer();

  @SuppressWarnings("try")
  public static void hand(
      PoseStack pose,
      SubmitNodeCollector collector,
      int light,
      float partial,
      boolean left,
      ItemStack stack) {
    try (var ignored = IrisDrawContext.forItem(stack.getItem())) {
      var gun = PortalGunIdentity.get(stack);
      var animation = PortalixClient.localAnimation();
      animation.synchronizePortals(
          PortalixClient.portals().activeMask(gun),
          PortalixClient.portals().secondaryActive(gun));
      GunHandRenderer.submit(pose, new ParticleCollector(collector), light, partial, left, stack, animation);
    }
  }

  @SuppressWarnings("try")
  static void submitModel(
      Argument argument, ItemDisplayContext context, PoseStack pose,
      SubmitNodeCollector collector, int light) {
    try (var ignored = IrisDrawContext.forItem(argument.item())) {
      var model = GunModels.world();
      Matrix4f[] matrices = model.idleMatrices();
      pose.pushPose();
      if (context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
          && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
        boolean icon = context == ItemDisplayContext.GUI;
        model.applyPresentation(
            icon ? GunPose.ICON : (context == ItemDisplayContext.GROUND ? GunPose.GROUND : GunPose.ITEM),
            pose, false);
        model.renderer().submit(pose, collector, matrices, light, icon, argument.variant(), argument.potato(), 0);
      } else {
        GunAnimator animation = PortalixClient.animation(argument.playerId());
        Vector3f grip = model.grip(matrices);
        model.applyPresentation(GunPose.WORLD_HAND, pose, context.leftHand());
        model.alignGrip(pose, grip);
        var indicator = GunGlowRenderer.light(argument.dryingSince(), Minecraft.getInstance().level.getGameTime(),
            argument.variant(), animation.hasEnergy(), animation.orange());
        model.renderer().submit(pose, collector, matrices, light, false,
            argument.variant(), argument.potato(), indicator.surface());
        var particles = new ParticleCollector(collector);
        GunGlowRenderer.submit(model, matrices, pose, particles, indicator);
        CarryParticleRenderer.world(argument.playerId(), model, matrices, pose, particles);
      }

      pose.popPose();
    }
  }

  @Override
  public void getExtents(Consumer<Vector3fc> out) {
    GunModels.world().bounds().getExtents(out);
  }

  @Override
  public Argument extractArgument(ItemStack stack) {
    return new Argument(ItemDisplayContext.NONE, -1, stack);
  }

  public record Argument(
      ItemDisplayContext context, int playerId, PortalGunVariant variant, boolean potato, Item item, long dryingSince) {
    public Argument(ItemDisplayContext context, int playerId, ItemStack stack) {
      this(context, playerId, PortalGunVariant.of(stack), PotatOS.attached(stack), stack.getItem(), GunMoisture.dryingSince(stack));
    }
  }
}
