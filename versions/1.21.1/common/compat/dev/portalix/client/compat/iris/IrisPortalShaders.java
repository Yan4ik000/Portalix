package dev.portalix.client.compat.iris;

import dev.portalix.client.portal.clip.PortalClipShaders;
import dev.portalix.client.portal.clip.PortalClipShaders.ClipAbi;
import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

public final class IrisPortalShaders {
  private static final Map<IrisShader, String> irisShaders = new HashMap<>();

  private enum IrisStage {
    VERTEX,
    FRAGMENT,
    GEOMETRY,
    EVALUATION
  }

  private record IrisShader(
      String source,
      IrisStage stage,
      boolean projected,
      boolean shadow,
      boolean terrain,
      boolean fallback,
      boolean clouds) {}

  private IrisPortalShaders() {}

  public record Program(
      String vertex, String geometry, String control, String evaluation, String fragment) {}

  public static Program program(
      String vertex,
      String geometry,
      String control,
      String evaluation,
      String fragment,
      ShaderKey key,
      boolean fallback) {
    boolean projected =
        switch (key.getProgram()) {
          case SkyBasic, SkyTextured -> false;
          default -> true;
        };
    boolean shadow = key.isShadow();
    boolean advanced = geometry != null || evaluation != null;
    boolean clouds = projected && !fallback && IrisShaderAbi.clouds(key);
    return new Program(
        advanced
            ? vertex
            : irisShader(vertex, IrisStage.VERTEX, projected, shadow, false, fallback, clouds),
        irisRasterShader(geometry, true, projected, shadow, false),
        control,
        geometry == null
            ? irisRasterShader(evaluation, false, projected, shadow, false)
            : evaluation,
        irisShader(fragment, IrisStage.FRAGMENT, projected, shadow, false, fallback, false));
  }

  private static String irisShader(
      String source,
      IrisStage stage,
      boolean projected,
      boolean shadow,
      boolean terrain,
      boolean fallback,
      boolean clouds) {
    if (source == null) return null;
    return irisShaders.computeIfAbsent(
        new IrisShader(
            source,
            stage,
            projected,
            shadow,
            terrain,
            fallback,
            clouds),
        IrisPortalShaders::patchIrisShader);
  }

  private static String irisRasterShader(
      String source, boolean geometry, boolean projected, boolean shadow, boolean terrain) {
    if (source == null) return null;
    var key =
        new IrisShader(
            source,
            geometry ? IrisStage.GEOMETRY : IrisStage.EVALUATION,
            projected,
            shadow,
            terrain,
            false,
            false);
    return irisShaders.computeIfAbsent(key, shader -> PortalClipShaders.patch(
        shader.source,
        true,
        IrisShaderAbi.HARDWARE_CLIPPING,
        new PortalShaderInterface(shader.projected, shader.terrain,
            "vec4 portalix_UnclippedPosition = gl_Position; ", shader.shadow),
        shader.stage == IrisStage.GEOMETRY,
        ClipAbi.IRIS));
  }

  public static Map<PatchShaderType, String> sodium(Map<PatchShaderType, String> program, boolean shadow) {
    var patched = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
    patched.putAll(program);
    boolean hasGeometry = program.get(PatchShaderType.GEOMETRY) != null;
    if (!hasGeometry && program.get(PatchShaderType.TESS_EVAL) == null) {
      patched.computeIfPresent(PatchShaderType.VERTEX, (stage, source) -> irisShader(
          source, IrisStage.VERTEX, true, shadow, true, false, false));
    }
    patched.computeIfPresent(PatchShaderType.GEOMETRY,
        (stage, source) -> irisRasterShader(source, true, true, shadow, true));
    if (!hasGeometry) {
      patched.computeIfPresent(PatchShaderType.TESS_EVAL,
          (stage, source) -> irisRasterShader(source, false, true, shadow, true));
    }
    patched.computeIfPresent(PatchShaderType.FRAGMENT, (stage, source) -> irisShader(
        source, IrisStage.FRAGMENT, true, shadow, true, false, false));
    return patched;
  }

  public static void clear() {
    irisShaders.clear();
  }

  private static String patchIrisShader(IrisShader shader) {
    boolean vertex = shader.stage == IrisStage.VERTEX;
    String source = shader.source;
    PortalShaderInterface shaderInterface;
    if (vertex && shader.projected && !shader.fallback) {
      var parsed = new GlslSource(source);
      shaderInterface = IrisShaderAbi.vertex(parsed, shader.shadow, shader.terrain, shader.clouds);
      if (shader.terrain && !parsed.hasDeclaration("vec3", "u_RegionOffset"))
        source += "\nuniform vec3 u_RegionOffset;\n";
    } else {
      shaderInterface = new PortalShaderInterface(shader.projected, shader.terrain, "", shader.shadow);
    }
    return PortalClipShaders.patch(
        source,
        vertex,
        IrisShaderAbi.HARDWARE_CLIPPING,
        shaderInterface,
        false,
        shader.fallback ? ClipAbi.IRIS_FALLBACK : ClipAbi.IRIS);
  }
}
