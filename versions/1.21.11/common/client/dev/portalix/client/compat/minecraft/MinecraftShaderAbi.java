package dev.portalix.client.compat.minecraft;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.Map;
import net.minecraft.resources.Identifier;

public record MinecraftShaderAbi(Identifier id) {
  public static final String CLIP_GUARD = "#ifdef PORTALIX_CLIP\n";

  public PortalShaderInterface vertex(GlslSource source, String glsl) {
    boolean projected = source.hasUniformBlock("Projection", null, Map.of("ProjMat", "mat4"));
    boolean terrain = source.hasUniformBlock("ChunkSection", null,
        Map.of("ModelViewMat", "mat4", "ChunkPosition", "ivec3"));
    if (id != null && (id.getNamespace().equals("minecraft")
        || id.getNamespace().equals("portalix"))) {
      boolean core = id.getPath().startsWith("core/");
      boolean screen = id.getNamespace().equals("minecraft")
          && (id.getPath().equals("core/screenquad")
              || id.getPath().equals("core/animate_sprite"));
      if ((core && !screen || source.hasIdentifier("ProjMat")) && !projected)
        throw new IllegalStateException("Unsupported projection shader interface: " + id);
      if ((id.equals(Identifier.withDefaultNamespace("core/terrain"))
          || source.hasIdentifier("ChunkPosition")) && !terrain)
        throw new IllegalStateException("Unsupported terrain shader interface: " + id);
    }
    return new PortalShaderInterface(projected, terrain, "");
  }
}
