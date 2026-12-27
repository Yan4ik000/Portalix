package dev.portalix.client.gun.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class PortalGunHud {
  private static final ResourceLocation RESET = PortalixMod.id("textures/gui/reset.png");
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
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    g.pose().pushPose();
    g.pose()
        .translate(
            Math.round(centerX * guiScale) / guiScale,
            Math.round(centerY * guiScale) / guiScale, 0);
    g.pose().scale(1.0F / guiScale, 1.0F / guiScale, 1);

    int mask = activeMask();
    var gun = PortalGunVariant.of(Minecraft.getInstance().player.getMainHandItem());
    var reset = PortalixClient.input().reset;
    float open = reset.openness();
    float reticleScale = RETICLE_SCALE * guiScale;
    if (open > 0) {
      ResetReticle.draw(reset, gun, mask, open, reticleScale, (x, y, size, u, v, argb) -> {
        RenderSystem.setShaderColor((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F,
            (argb & 255) / 255F, (argb >>> 24) / 255F);
        g.blit(RESET, x, y, size, size, u, v, ResetReticle.TILE, ResetReticle.TILE,
            ResetReticle.WIDTH, ResetReticle.HEIGHT);
      });
      RenderSystem.setShaderColor(1, 1, 1, 1);
    } else {
      String path = "textures/gui/" + gun.palette() + "/reticle_";
      drawReticle(g, PortalixMod.id(path + ((mask & 1) != 0 ? 2 : 0) + ".png"), -30, -42, reticleScale);
      drawReticle(g, PortalixMod.id(path + ((mask & 2) != 0 ? 3 : 1) + ".png"), -18, -22, reticleScale);
    }

    g.pose().popPose();
    RenderSystem.disableBlend();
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
