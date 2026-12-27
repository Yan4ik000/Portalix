package dev.portalix.client.gun.render;

import dev.portalix.api.PortalColor;
import dev.portalix.client.gun.PortalReset;
import dev.portalix.item.PortalGunVariant;

final class ResetReticle {
  // The atlas has 24 poses per arc, paired by side for empty, filled and highlighted arcs.
  private static final int FRAMES = 24;
  private static final int ICONS = 6 * FRAMES;
  static final int TILE = 112;
  static final int COLUMNS = 12;
  static final int WIDTH = COLUMNS * TILE;
  static final int HEIGHT = 13 * TILE;

  interface Blit {
    void draw(int x, int y, int size, int u, int v, int argb);
  }

  private ResetReticle() {}

  static void draw(PortalReset reset, PortalGunVariant gun, int mask, float open, float scale, Blit blit) {
    var selected = reset.selection();
    int frame = Math.max(0, Math.round(open * FRAMES) - 1);
    for (var color : PortalColor.values()) {
      boolean orange = color == PortalColor.ORANGE;
      boolean active = (mask & color.mask()) != 0;
      boolean lit = selected == color;
      int row = (lit ? 4 : active ? 2 : 0) + (orange ? 1 : 0);
      int tint = gun.reticleColor(orange);
      float opacity = !active ? .18F : selected != null && !lit ? .46F : 1;
      int alpha = Math.round(255 * (1 - open * (1 - opacity)));
      tile(blit, row * FRAMES + frame, orange ? 40 : -40, scale, alpha << 24 | tint);
    }
    if (selected == null) return;
    boolean orange = selected == PortalColor.ORANGE;
    int side = orange ? 1 : -1;
    tile(blit, ICONS + (orange ? 0 : 1), side * (13 + 10 * open), scale, 0xFFFFFFFF);
    tile(blit, ICONS + 2, side * (35 + 46 * open), scale, 0xFF000000 | gun.reticleColor(orange));
  }

  private static void tile(Blit blit, int tile, float center, float scale, int argb) {
    int size = Math.round(TILE * scale);
    blit.draw(Math.round(center * scale) - size / 2, -size / 2, size,
        tile % COLUMNS * TILE, tile / COLUMNS * TILE, argb);
  }
}
