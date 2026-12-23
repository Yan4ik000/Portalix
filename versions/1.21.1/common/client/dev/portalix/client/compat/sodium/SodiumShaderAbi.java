package dev.portalix.client.compat.sodium;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.portal.clip.PortalClipShaders;
import dev.portalix.client.render.GlslSource;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public final class SodiumShaderAbi {
  public static final String SEPARATE_OCCLUSION =
      SodiumShaderLayout.OCCLUSION_DEFINE ? "PORTALIX_IRIS_TERRAIN_AO" : "portalix_SeparateAo";
  private static final String OCCLUSION_COLOR = "v_Color = vec4(v_Color.rgb * _vert_color.a, 1.0);";

  public record Bindings(boolean clipBlock, int separateOcclusion) {}

  enum VertexInputs {
    STANDALONE_UNIFORMS,
    UNIFORM_BLOCK,
    MACROS
  }

  private SodiumShaderAbi() {}

  public static boolean terrain(ResourceLocation shader) {
    return shader != null && shader.getNamespace().equals("sodium")
        && shader.getPath().equals("blocks/block_layer_opaque");
  }

  public static String clipLegacy(ResourceLocation file, String source, boolean vertex) {
    int header = source.indexOf('\n') + 1;
    String defines = "#define PORTALIX_CLIP\n";
    if (vertex) defines += "uniform bool " + SEPARATE_OCCLUSION + ";\n";
    var shader = file.withPath(path -> path.substring(0, path.length() - 4));
    return PortalClipShaders.shader(shader, source.substring(0, header) + defines + source.substring(header), vertex);
  }

  public static PortalShaderInterface vertex(GlslSource source) {
    var inputs = SodiumShaderLayout.INPUTS;
    boolean matrices = switch (inputs) {
      case STANDALONE_UNIFORMS -> source.hasDeclaration("mat4", "u_ProjectionMatrix")
          && source.hasDeclaration("mat4", "u_ModelViewMatrix");
      case UNIFORM_BLOCK -> source.hasUniformBlock("u_Globals", null,
          Map.of("u_ProjectionMatrix", "mat4", "u_ModelViewMatrix", "mat4"));
      case MACROS -> true;
    };
    if (!matrices
        || !source.hasDeclaration("vec3", "u_RegionOffset")
        || !input(source, inputs, "vec3", "_vert_position")
        || !input(source, inputs, "uint", "_draw_id")
        || source.function("vec3", "_get_draw_translation", "uint") < 0)
      throw new IllegalStateException("Unsupported Sodium terrain shader interface");
    String occlusion = "";
    if (source.hasDeclaration("vec4", "v_Color") && input(source, inputs, "vec4", "_vert_color")) {
      occlusion = SodiumShaderLayout.OCCLUSION_DEFINE
          ? "\n#ifdef " + SEPARATE_OCCLUSION + "\n" + OCCLUSION_COLOR + "\n#endif\n"
          : "if (" + SEPARATE_OCCLUSION + ") " + OCCLUSION_COLOR + " ";
    }
    String section = source.hasIdentifier("u_CameraOffset")
        ? "u_RegionOffset + _get_draw_translation(_draw_id) - round(u_CameraOffset + portalix_CameraFraction.xyz)"
        : "round(u_RegionOffset + _get_draw_translation(_draw_id) - portalix_CameraFraction.xyz)";
    return new PortalShaderInterface(true, true,
        "vec3 section = " + section + "; "
            + "vec3 position = (_vert_position + section) + portalix_CameraFraction.xyz; "
            + "gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * vec4(position, 1.0); "
            + occlusion);
  }

  private static boolean input(GlslSource source, VertexInputs inputs, String type, String name) {
    return inputs == VertexInputs.MACROS ? source.hasIdentifier(name) : source.hasDeclaration(type, name);
  }
}
