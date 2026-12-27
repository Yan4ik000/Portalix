package dev.portalix.client.gun.render;

import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class PortalGunHud {
  private static final Identifier RESET = PortalixMod.id("textures/gui/reset.png");
  private static final int CROSSHAIR_SIZE = 15;
  private static final float RETICLE_SCALE = 1.0F / 3.0F;

  private PortalGunHud() {}

  public static int activeMask() {
    var player = Minecraft.getInstance().player;
    return player == null
        ? 0
        : PortalixClient.portals().activeMask(PortalGunIdentity.get(player.getMainHandItem()));
  }

  public static void render(GuiGraphicsExtractor g) {
    float guiScale = Minecraft.getInstance().getWindow().getGuiScale();
    float centerX = (g.guiWidth() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0F;
    float centerY = (g.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2.0F;
    g.nextStratum();
    g.pose().pushMatrix();
    g.pose()
        .translate(
            Math.round(centerX * guiScale) / guiScale,
            Math.round(centerY * guiScale) / guiScale);
    g.pose().scale(1.0F / guiScale);

    int mask = activeMask();
    var gun = PortalGunVariant.of(Minecraft.getInstance().player.getMainHandItem());
    var reset = PortalixClient.input().reset;
    float open = reset.openness();
    float reticleScale = RETICLE_SCALE * guiScale;
    if (open > 0) {
      ResetReticle.draw(reset, gun, mask, open, reticleScale, (x, y, size, u, v, argb) -> {
        g.blit(GunMaterialTypes.hudTexture(), RESET, x, y, u, v, size, size, ResetReticle.TILE, ResetReticle.TILE,
            ResetReticle.WIDTH, ResetReticle.HEIGHT, argb);
      });
    } else {
      String path = "textures/gui/" + gun.palette() + "/reticle_";
      drawReticle(g, PortalixMod.id(path + ((mask & 1) != 0 ? 2 : 0) + ".png"), -30, -42, reticleScale);
      drawReticle(g, PortalixMod.id(path + ((mask & 2) != 0 ? 3 : 1) + ".png"), -18, -22, reticleScale);
    }

    g.pose().popMatrix();
  }

  private static void drawReticle(
      GuiGraphicsExtractor graphics, Identifier texture, int x, int y, float scale) {
    // Align texture edges to framebuffer pixels to avoid extra filtering from subpixel offsets.
    graphics.blit(
        texture,
        Math.round(x * scale),
        Math.round(y * scale),
        Math.round((x + 48) * scale),
        Math.round((y + 64) * scale),
        0.0F,
        1.0F,
        0.0F,
        1.0F);
  }
}
