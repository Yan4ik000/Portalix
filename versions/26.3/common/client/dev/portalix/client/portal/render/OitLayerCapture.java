package dev.portalix.client.portal.render;

import dev.portalix.client.render.GlslSource;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.ShadercIncludeResult;

record OitLayerCapture(String fragment, String include) {
  static final Identifier OIT_SAMPLE = Identifier.withDefaultNamespace("oit_sample.glsl");
  private static final Pattern SAMPLE_FUNCTION = Pattern.compile(
      "\\bvec4\\s+sampleColorForAccumulation\\s*\\(\\s*vec4\\s+color\\s*(,\\s*float\\s+deviceDepth\\s*)?\\)\\s*\\{");
  private static final Pattern COLOR_OUTPUT =
      Pattern.compile("\\blayout\\s*\\(\\s*location\\s*=\\s*0\\s*\\)\\s*out\\s+vec4\\s+fragColor\\b");

  static @Nullable OitLayerCapture patch(Identifier id, String source, long includeResult) {
    String namespace = id.getNamespace();
    if (!namespace.equals("minecraft") && !namespace.equals("sodium")
        && !namespace.equals("portalix")) return null;

    boolean portalParticle = namespace.equals("portalix")
        && source.contains("writePortalParticle(");
    if (!portalParticle && (!COLOR_OUTPUT.matcher(source).find()
        || !source.contains("sampleColorForAccumulation("))) return null;

    var parsed = new GlslSource(source);
    int main = parsed.function("void", "main");
    if (main < 0) return null;
    String name = parsed.uniqueIdentifier("portalix_oitOriginalMain");
    var result = ShadercIncludeResult.create(includeResult);
    String utility = MemoryUtil.memUTF8(result.content(), Math.toIntExact(result.content_length()));
    // The one-argument overload delegates to the explicit-depth form in 26.4.
    // Instrument that form so clouds and particles contribute their own depth.
    var function = SAMPLE_FUNCTION.matcher(utility);
    if (!function.find()) return null;
    boolean explicitDepth = function.group(1) != null;
    if (!explicitDepth && !portalParticle && source.contains("gl_FragDepth")) return null;
    String depth = explicitDepth ? "portalix_oitDepth" : portalParticle ? "gl_FragDepth" : "gl_FragCoord.z";
    String patched = source.substring(0, main) + name + source.substring(main + "main".length())
        + """

        #ifdef PORTALIX_OIT_LAYER_CAPTURE
        uniform sampler2D PortalWaveDepth;
        layout(location = 1) out vec4 portalix_oitForeground;

        void main() {
            %s();
            ivec2 pixel = ivec2(gl_FragCoord.xy);
            float split = texelFetch(PortalWaveDepth, pixel, 0).r;
            portalix_oitForeground = split > 0.0 && %s > split
                ? vec4(fragColor.rgb, portalix_oitAbsorbance) : vec4(0.0);
        }
        #endif
        """.formatted(name, depth);

    String patchedUtility = utility.substring(0, function.start()) + """
        #ifdef PORTALIX_OIT_LAYER_CAPTURE
        float portalix_oitAbsorbance = 0.0;
        %s
        #endif
        """.formatted(explicitDepth ? "float portalix_oitDepth = 0.0;" : "")
        + utility.substring(function.start(), function.end()) + """

        #ifdef PORTALIX_OIT_LAYER_CAPTURE
            %s
        #ifndef OIT_ADDITIVE
            portalix_oitAbsorbance = toAbsorbance(1.0 - color.a);
        #endif
        #endif
        """.formatted(explicitDepth ? "portalix_oitDepth = deviceDepth;" : "")
        + utility.substring(function.end());
    return new OitLayerCapture(patched, patchedUtility);
  }
}
