package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.sodium.SodiumRenderVersions;
import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.Map;
import net.irisshaders.iris.pipeline.programs.ShaderKey;

final class IrisShaderAbi {
  static final boolean HARDWARE_CLIPPING = true;

  private IrisShaderAbi() {}

  static boolean clouds(ShaderKey key) {
    return key == ShaderKey.CLOUDS;
  }

  private static boolean generatedClouds(GlslSource source) {
    // Only the core transformer injects/renames UV1; compatibility clouds generate vertices.
    if (source.hasIdentifier("iris_UV1")) {
      if (source.hasIdentifier("iris_cloudPos") || source.hasIdentifier("iris_cloudsMain"))
        throw new IllegalStateException("Ambiguous Iris cloud shader interface");
      return false;
    }
    return true;
  }

  static PortalShaderInterface vertex(
      GlslSource source, boolean shadow, boolean terrain, boolean clouds) {
    String position;
    if (terrain) {
      boolean separate = SodiumRenderVersions.SECTION_COLLECTORS;
      String projection = separate ? "iris_ProjectionMatrix" : "u_ProjectionMatrix";
      String modelView = separate ? "iris_ModelViewMatrix" : "u_ModelViewMatrix";
      boolean matrices = separate
          ? source.hasDeclaration("mat4", projection) && source.hasDeclaration("mat4", modelView)
          : source.hasUniformBlock("u_Globals", null, Map.of(projection, "mat4", modelView, "mat4"));
      if (!matrices) throw new IllegalStateException("Unsupported Iris terrain shader interface");
      String vertex;
      if (source.function("vec4", "getVertexPosition") >= 0) {
        vertex = "getVertexPosition()";
      } else {
        if (!source.hasDeclaration("vec3", "_vert_position")
            || !source.hasDeclaration("uint", "_draw_id")
            || source.function("vec3", "_get_draw_translation", "uint") < 0)
          throw new IllegalStateException("Unsupported Iris core terrain shader interface");
        vertex = "vec4(_vert_position + u_RegionOffset + _get_draw_translation(_draw_id), 1.0)";
      }
      position = projection + " * " + modelView + " * " + vertex;
    } else {
      if (!source.hasUniformBlock("iris_Projection", null, Map.of("iris_ProjMat", "mat4"))
          || !source.hasUniformBlock("iris_DynamicTransforms", "iris_transforms",
              Map.of("ModelViewMat", "mat4", "ModelOffset", "vec3")))
        throw new IllegalStateException("Unsupported Iris entity shader interface");
      String vertex;
      if (clouds && generatedClouds(source)) {
        if (!source.hasUniformBlock("iris_CloudInfo", "iris_Clouds",
                Map.of("CloudColor", "vec4", "CloudOffset", "vec3", "CellSize", "vec3"))
            || !source.hasDeclaration("vec3", "iris_cloudPos")
            || source.function("void", "iris_cloudsMain") < 0)
          throw new IllegalStateException("Unsupported Iris generated cloud shader interface");
        vertex = "iris_cloudPos";
      } else {
        if (!source.hasDeclaration("vec3", "iris_Position"))
          throw new IllegalStateException("Unsupported Iris vertex position interface");
        vertex = "iris_Position";
      }
      position = "iris_ProjMat * iris_transforms.ModelViewMat * vec4("
          + vertex + " + iris_transforms.ModelOffset, 1.0)";
    }
    return new PortalShaderInterface(true, terrain,
        "vec4 portalix_UnclippedPosition = " + position + "; ", shadow);
  }
}
