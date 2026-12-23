package dev.portalix.client.gun.render;

import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class PortalGunHud {
  private static final int CROSSHAIR_SIZE = 15;
  private static final float RETICLE_SCALE = 1.0F / 3.0F;

  private PortalGunHud() {}

  public static int activeMask() {
    var player = Minecraft.getInstance().player;
    return player == null
        ? 0
        : PortalixClient.portals().activeMask(PortalGunIdentity.get(player.getMainHandItem()));
  }

  public static void render(GuiGraphics g) {
    float guiScale = (float) Minecraft.getInstance().getWindow().getGuiScale();
    float centerX = (g.guiWidth() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0F;
    float centerY = (g.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0F;
    g.flush();
    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
    com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    g.pose().pushPose();
    g.pose()
        .translate(
            Math.round(centerX * guiScale) / guiScale,
            Math.round(centerY * guiScale) / guiScale, 0);
    g.pose().scale(1.0F / guiScale, 1.0F / guiScale, 1);

    int mask = activeMask();
    boolean blue = (mask & 1) != 0;
    boolean orange = (mask & 2) != 0;

    String palette =
        PortalGunVariant.of(Minecraft.getInstance().player.getMainHandItem()).palette();
    ResourceLocation blueTex =
        PortalixMod.id("textures/gui/" + palette + "/reticle_" + (blue ? 2 : 0) + ".png");
    ResourceLocation orangeTex =
        PortalixMod.id("textures/gui/" + palette + "/reticle_" + (orange ? 3 : 1) + ".png");

    float reticleScale = RETICLE_SCALE * guiScale;
    drawReticle(g, blueTex, -30, -42, reticleScale);
    drawReticle(g, orangeTex, -18, -22, reticleScale);

    g.pose().popPose();
    com.mojang.blaze3d.systems.RenderSystem.disableBlend();
  }

  private static void drawReticle(
      GuiGraphics graphics, ResourceLocation texture, int x, int y, float scale) {
    // Align texture edges to framebuffer pixels to avoid extra filtering from subpixel offsets.
    int left = Math.round(x * scale);
    int top = Math.round(y * scale);
    graphics.blit(texture, left, top, Math.round((x + 48) * scale) - left,
        Math.round((y + 64) * scale) - top, 0F, 0F, 48, 64, 48, 64);
  }
}
