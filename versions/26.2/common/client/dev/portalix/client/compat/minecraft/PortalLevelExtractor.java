package dev.portalix.client.compat.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;

// Construction precedes the portal render scope. Only these extractors borrow the primary terrain tracker.
public final class PortalLevelExtractor extends LevelExtractor {
  PortalLevelExtractor(Minecraft client, LevelRenderState state, LevelRenderer renderer, ClientLevel level) {
    super(client, state, renderer);
    setLevel(level);
  }
}
