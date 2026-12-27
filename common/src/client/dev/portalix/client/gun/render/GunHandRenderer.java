package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.compat.minecraft.EntityRenderAccess;
import dev.portalix.client.gun.animation.GunAnimator;
import dev.portalix.client.gun.animation.GunEquipAnimation;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.gun.model.GunPose;
import dev.portalix.client.particle.CarryParticleRenderer;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.ModItems;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.item.PotatOS;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class GunHandRenderer {
  private GunHandRenderer() {}

  // Decide at the call site, before hand animation mods can pose the arm and item together.
  public static boolean renderVanillaArm(
      InteractionHand hand, ItemStack stack, ItemStack mainHand, Consumer<ItemStack> renderGun) {
    if (hand == InteractionHand.MAIN_HAND) {
      ItemStack displayed = PortalixClient.displayedGun();
      if (!displayed.isEmpty()) {
        renderGun.accept(displayed);
        return false;
      }
    } else if (PortalixMod.isPortalix(mainHand)) {
      return false;
    }
    return !PortalixMod.isPortalix(stack);
  }

  static void submit(
      PoseStack pose, ParticleCollector particles, int light, float partial, boolean left,
      ItemStack stack, GunAnimator animation) {
    pose.pushPose();
    var matrices = submitModel(pose, particles, light, partial, left, stack, animation);
    CarryParticleRenderer.hand(GunModels.view(), matrices, pose, particles, partial);
    pose.popPose();
  }

  @SuppressWarnings("try")
  public static void warmup(ParticleCollector particles) {
    // Sample a separate draw animation without equipping the player or touching their carry effects.
    var stack = new ItemStack(ModItems.gun(PortalGunVariant.STANDARD));
    var animation = new GunAnimator();
    new GunEquipAnimation(animation).tick(stack, 0);
    animation.synchronizePortals(1, false);
    var pose = new PoseStack();
    EntityRenderAccess.rotate(pose, PortalSceneFrame.cameraState().orientation);
    pose.translate(0, 0, -3);
    try (var ignored = IrisDrawContext.forItem(stack.getItem())) {
      submitModel(pose, particles, 0xF000F0, .5F, false, stack, animation);
    }
  }

  private static Matrix4f[] submitModel(
      PoseStack pose, ParticleCollector particles, int light, float partial, boolean left,
      ItemStack stack, GunAnimator animation) {
    var variant = PortalGunVariant.of(stack);
    var model = GunModels.view();
    float[] sample = animation.sample(partial);
    Matrix4f[] matrices = model.skinMatrices(sample);
    model.applyPresentation(GunPose.HAND, pose, left);
    Minecraft mc = Minecraft.getInstance();
    if (mc.player != null) {
      float time = mc.player.tickCount + partial;
      double speed = Math.min(mc.player.getDeltaMovement().horizontalDistance() * 4.0, 1.0);
      pose.translate(
          Math.sin(time * 0.4) * speed * 0.07, Math.sin(time * 0.8) * speed * 0.045, 0.0);
    }

    var indicator = GunGlowRenderer.light(GunMoisture.dryingSince(stack), mc.level.getGameTime(),
        variant, animation.hasEnergy(), animation.orange());
    pose.pushPose();
    try {
      var geometry = model.applyRootMotion(pose, sample, matrices);
      model.renderer().submit(pose, particles.target(), geometry, light, false,
          variant, PotatOS.attached(stack), indicator.surface());
    } finally {
      pose.popPose();
    }
    GunGlowRenderer.submit(model, matrices, pose, particles, indicator);
    return matrices;
  }
}
