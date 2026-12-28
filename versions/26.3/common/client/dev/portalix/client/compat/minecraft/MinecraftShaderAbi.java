package dev.portalix.client.compat.minecraft;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.Map;
import net.minecraft.resources.Identifier;

public record MinecraftShaderAbi(Identifier id) {
  public static final Identifier SCREEN_QUAD = Identifier.withDefaultNamespace("core/screenquad");
  private static final Identifier SCREEN_TRIANGLE = Identifier.withDefaultNamespace("core/screentriangle");
  private static final Identifier SKY_OCCLUDER = Identifier.withDefaultNamespace("core/sky_occluder");
  private static final Identifier ANIMATE_SPRITE = Identifier.withDefaultNamespace("core/animate_sprite");
  public static final String CLIP_GUARD = "#ifdef PORTALIX_CLIP\n";

  public static boolean screen(Identifier vertex) {
    return SCREEN_QUAD.equals(vertex) || SCREEN_TRIANGLE.equals(vertex)
        || SKY_OCCLUDER.equals(vertex) || ANIMATE_SPRITE.equals(vertex);
  }

  public PortalShaderInterface vertex(GlslSource source, String glsl) {
    boolean projected = glsl.contains("<minecraft:projection.glsl>")
        || source.hasUniformBlock("Projection", null, Map.of("ProjMat", "mat4"));
    boolean terrain = source.hasUniformBlock("ChunkSection", null,
        Map.of("ModelViewMat", "mat4", "ChunkPosition", "ivec3"))
        || glsl.contains("<minecraft:terrainglobals.glsl>") && source.hasIdentifier("ChunkPosition");
    if (id != null && (id.getNamespace().equals("minecraft")
        || id.getNamespace().equals("portalix"))) {
      boolean core = id.getPath().startsWith("core/");
      if ((core && !screen(id) || source.hasIdentifier("ProjMat")) && !projected)
        throw new IllegalStateException("Unsupported projection shader interface: " + id);
      if ((id.equals(Identifier.withDefaultNamespace("core/terrain"))
          || source.hasIdentifier("ChunkPosition")) && !terrain)
        throw new IllegalStateException("Unsupported terrain shader interface: " + id);
    }
    return new PortalShaderInterface(projected, terrain, "");
  }
}
