package dev.portalix.client.compat.minecraft;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import net.minecraft.resources.ResourceLocation;

public record MinecraftShaderAbi(ResourceLocation id) {
  public static final String CLIP_GUARD = "";

  public PortalShaderInterface vertex(GlslSource source, String glsl) {
    boolean projected = source.hasIdentifier("ProjMat");
    boolean terrain = source.hasIdentifier("ChunkOffset");
    return new PortalShaderInterface(projected, terrain, "");
  }
}
