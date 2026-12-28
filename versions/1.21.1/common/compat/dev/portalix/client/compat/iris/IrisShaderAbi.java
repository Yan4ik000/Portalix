package dev.portalix.client.compat.iris;

import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import net.irisshaders.iris.pipeline.programs.ShaderKey;

final class IrisShaderAbi {
  static final boolean HARDWARE_CLIPPING = false;

  private IrisShaderAbi() {}

  static boolean clouds(ShaderKey key) {
    return false;
  }

  static PortalShaderInterface vertex(
      GlslSource source, boolean shadow, boolean terrain, boolean clouds) {
    String position;
    if (terrain) {
      if (!source.hasDeclaration("mat4", "iris_ProjectionMatrix")
          || !source.hasDeclaration("mat4", "iris_ModelViewMatrix"))
        throw new IllegalStateException("Unsupported Iris terrain shader interface");
      if (source.function("vec4", "getVertexPosition") >= 0) {
        position = "iris_ProjectionMatrix * iris_ModelViewMatrix * getVertexPosition()";
      } else {
        if (!source.hasDeclaration("vec3", "_vert_position")
            || !source.hasDeclaration("uint", "_draw_id")
            || source.function("vec3", "_get_draw_translation", "uint") < 0)
          throw new IllegalStateException("Unsupported Iris core terrain shader interface");
        position = "iris_ProjectionMatrix * iris_ModelViewMatrix * vec4("
            + "_vert_position + u_RegionOffset + _get_draw_translation(_draw_id), 1.0)";
      }
    } else {
      if (!source.hasDeclaration("mat4", "iris_ProjMat")
          || !source.hasDeclaration("mat4", "iris_ModelViewMat")
          || !source.hasDeclaration("vec3", "iris_Position"))
        throw new IllegalStateException("Unsupported Iris entity shader interface");
      String offset = source.hasDeclaration("vec3", "iris_ChunkOffset") ? " + iris_ChunkOffset" : "";
      position = "iris_ProjMat * iris_ModelViewMat * vec4(iris_Position" + offset + ", 1.0)";
    }
    return new PortalShaderInterface(true, terrain,
        "vec4 portalix_UnclippedPosition = " + position + "; ", shadow);
  }
}
