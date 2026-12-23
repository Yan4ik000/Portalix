package dev.portalix.client.compat.minecraft;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.Map;
import net.minecraft.resources.Identifier;

public final class MinecraftShaderAbi {
  public static final Identifier SCREEN_QUAD = Identifier.withDefaultNamespace("core/screenquad");

  private MinecraftShaderAbi() {}

  public static PortalShaderInterface vertex(Identifier shader, GlslSource source, String glsl) {
    boolean projected = glsl.contains("<minecraft:projection.glsl>")
        || source.hasUniformBlock("Projection", null, Map.of("ProjMat", "mat4"));
    boolean terrain = source.hasUniformBlock("ChunkSection", null,
        Map.of("ModelViewMat", "mat4", "ChunkPosition", "ivec3"))
        || glsl.contains("<minecraft:terrainglobals.glsl>") && source.hasIdentifier("ChunkPosition");
    if (shader != null && (shader.getNamespace().equals("minecraft")
        || shader.getNamespace().equals("portalix"))) {
      boolean core = shader.getPath().startsWith("core/");
      boolean screen = SCREEN_QUAD.equals(shader)
          || shader.equals(Identifier.withDefaultNamespace("core/animate_sprite"));
      if ((core && !screen || source.hasIdentifier("ProjMat")) && !projected)
        throw new IllegalStateException("Unsupported projection shader interface: " + shader);
      if ((shader.equals(Identifier.withDefaultNamespace("core/terrain"))
          || source.hasIdentifier("ChunkPosition")) && !terrain)
        throw new IllegalStateException("Unsupported terrain shader interface: " + shader);
    }
    return new PortalShaderInterface(projected, terrain, "");
  }
}
