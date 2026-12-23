package dev.portalix.client.compat.minecraft;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import net.minecraft.resources.ResourceLocation;

public final class MinecraftShaderAbi {
  private MinecraftShaderAbi() {}

  public static PortalShaderInterface vertex(ResourceLocation shader, GlslSource source, String glsl) {
    boolean projected = source.hasIdentifier("ProjMat");
    boolean terrain = source.hasIdentifier("ChunkOffset");
    return new PortalShaderInterface(projected, terrain, "");
  }
}
