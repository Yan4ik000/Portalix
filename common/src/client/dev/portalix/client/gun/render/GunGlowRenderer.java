package dev.portalix.client.gun.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.client.gun.model.GunModel;
import dev.portalix.client.particle.GunIndicatorRenderer;
import dev.portalix.client.particle.ParticleCollector;
import dev.portalix.client.render.BillboardOrientation;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

final class GunGlowRenderer {
  record Light(int surface, int particles) {
    private static final Light OFF = new Light(0, 0);
    private static final Light RED = new Light(0xff180a, 0xff180a);
    private static final Light GREEN = new Light(0x20ff40, 0x20ff40);
  }

  static Light light(long dryingSince, long now, PortalGunVariant variant, boolean energized, boolean orange) {
    return switch (GunMoisture.indicator(dryingSince, now)) {
      case OFF -> Light.OFF;
      case RED -> Light.RED;
      case GREEN -> Light.GREEN;
      case NORMAL -> energized
          ? new Light(variant.particleGlowColor(orange), variant.indicatorColor(orange)) : Light.OFF;
    };
  }

  static void submit(
      GunModel mesh,
      Matrix4f[] matrices,
      PoseStack pose,
      ParticleCollector collector,
      Light light) {
    if (light.surface() == 0) return;
    Matrix4f modelToView =
        mesh.isWorld()
            ? new Matrix4f(RenderSystem.getModelViewStack()).mul(pose.last().pose())
            : new Matrix4f(pose.last().pose());
    BillboardOrientation facing = new BillboardOrientation(modelToView);
    Minecraft mc = Minecraft.getInstance();
    float phase =
        mc.player == null
            ? 0.0F
            : (mc.player.tickCount + MinecraftEntityMotion.partial(mc))
                / 20.0F;
    GunIndicatorRenderer.submit(mesh, matrices, pose, collector, facing, light.particles(), phase);
  }
}
