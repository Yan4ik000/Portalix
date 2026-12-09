package dev.portalix.client.compat.iris;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.portal.clip.PortalClipShaders;
import dev.portalix.client.portal.clip.PortalClipShaders.ClipAbi;
import dev.portalix.client.portal.clip.PortalShaderInterface;
import dev.portalix.client.render.GlslSource;
import java.util.HashMap;
import java.util.Map;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.transform.Patch;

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
      boolean clouds,
      boolean zeroToOne, boolean hardwareClip) {}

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
    return program(vertex, geometry, control, evaluation, fragment, key, fallback, true);
  }

  public static Program program(String vertex, String geometry, String control, String evaluation,
      String fragment, ShaderKey key, boolean fallback, boolean hardwareClip) {
    boolean projected =
        switch (key.getProgram()) {
          case SkyBasic, SkyTextured -> false;
          default -> true;
        };
    boolean shadow = key.isShadow();
    boolean terrain = !fallback && key.patch == Patch.SODIUM;
    boolean advanced = geometry != null || evaluation != null;
    boolean clouds = projected && !fallback && !terrain && key == ShaderKey.CLOUDS;
    return new Program(
        advanced
            ? vertex
            : irisShader(vertex, IrisStage.VERTEX, projected, shadow, terrain, fallback, clouds, hardwareClip),
        irisRasterShader(geometry, true, projected, shadow, terrain, hardwareClip),
        control,
        geometry == null
            ? irisRasterShader(evaluation, false, projected, shadow, terrain, hardwareClip)
            : evaluation,
        irisShader(fragment, IrisStage.FRAGMENT, projected, shadow, terrain, fallback, false, hardwareClip));
  }

  private static String irisShader(
      String source,
      IrisStage stage,
      boolean projected,
      boolean shadow,
      boolean terrain,
      boolean fallback,
      boolean clouds, boolean hardwareClip) {
    if (source == null) return null;
    return irisShaders.computeIfAbsent(
        new IrisShader(
            source,
            stage,
            projected,
            shadow,
            terrain,
            fallback,
            clouds,
            false, hardwareClip),
        IrisPortalShaders::patchIrisShader);
  }

  private static String irisRasterShader(
      String source, boolean geometry, boolean projected, boolean shadow, boolean terrain, boolean hardwareClip) {
    if (source == null) return null;
    var key =
        new IrisShader(
            source,
            geometry ? IrisStage.GEOMETRY : IrisStage.EVALUATION,
            projected,
            shadow,
            terrain,
            false,
            false,
            RenderSystem.getDevice().getDeviceInfo().isZZeroToOne(), hardwareClip);
    return irisShaders.computeIfAbsent(
        key,
        shader -> {
          String position =
              shader.shadow && shader.zeroToOne
                  ? "vec4(gl_Position.xy, 2.0 * gl_Position.z - gl_Position.w, gl_Position.w)"
                  : "gl_Position";
          return PortalClipShaders.patch(
                  shader.source,
                  true,
                  shader.hardwareClip,
                  new PortalShaderInterface(
                      shader.projected,
                      shader.terrain,
                      "vec4 portalix_UnclippedPosition = " + position + "; ",
                      shader.shadow),
                  shader.stage == IrisStage.GEOMETRY,
                  ClipAbi.IRIS);
        });
  }

  public static void clear() {
    irisShaders.clear();
  }

  private static String patchIrisShader(IrisShader shader) {
    boolean vertex = shader.stage == IrisStage.VERTEX;
    var shaderInterface = vertex && shader.projected && !shader.fallback
        ? IrisShaderAbi.vertex(new GlslSource(shader.source), shader.shadow, shader.terrain, shader.clouds)
        : new PortalShaderInterface(shader.projected, shader.terrain, "", shader.shadow);
    return PortalClipShaders.patch(
        shader.source,
        vertex,
        shader.hardwareClip,
        shaderInterface,
        false,
        shader.fallback ? ClipAbi.IRIS_FALLBACK : ClipAbi.IRIS);
  }
}
