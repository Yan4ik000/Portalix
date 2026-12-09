#version 330
#extension GL_ARB_separate_shader_objects : require
#include <portalix:portal_particle_depth.glsl>
#include <portalix:color_space.glsl>
#include <minecraft:oit_common.glsl>
#include <minecraft:oit_depth_sample.glsl>
#include <minecraft:oit_sample.glsl>

uniform sampler2D Sampler0;
uniform sampler2D OpaqueColor;
uniform sampler2D OpaqueDepth;
uniform sampler2D CompositedColor;
#ifdef PORTALIX_LAYERED_REFRACTION
uniform sampler2D PortalWaveDepth;
uniform sampler2D PortalForeground;
uniform sampler2D PortalAccumulated;
#endif

layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;
layout(location = 3) in vec3 worldPosition;
layout(location = 0) out vec4 fragColor;

bool inFront(float sceneDepth, float waveDepth) {
    return sceneDepth > waveDepth;
}

const vec2 TAP_OFFSETS[4] = vec2[4](
    vec2(2.0, 1.0), vec2(-1.0, 1.0), vec2(-1.0, -2.0), vec2(2.0, -2.0)
);
const float TAP_WEIGHTS[4] = float[4](0.222222194, 0.444444388, 0.222222194, 0.111111097);

#ifdef PORTALIX_LAYERED_REFRACTION
struct BehindWave {
    vec3 color;
    float visibility;
};

BehindWave backgroundAt(ivec2 pixel, vec4 foreground) {
    vec3 scene = texelFetch(CompositedColor, pixel, 0).rgb;
    if (all(equal(foreground, vec4(0.0)))) return BehindWave(scene, 1.0);
    float visibility = exp(-foreground.a);
    if (visibility < OIT_FULLY_OPAQUE_TOTAL_TRANSMITTANCE) return BehindWave(scene, 0.0);

    float transmission = sampleTransmittance(pixel, 100000.0, 1.0);
    if (transmission < OIT_FULLY_OPAQUE_TOTAL_TRANSMITTANCE) transmission = 0.0;
    vec4 accumulated = texelFetch(PortalAccumulated, pixel, 0);
    float normalization = accumulated.a > 0.00001 ? (1.0 - transmission) / accumulated.a : 1.0;
    vec3 behind = max(accumulated.rgb - foreground.rgb, vec3(0.0));
    vec3 opaque = texelFetch(OpaqueColor, pixel, 0).rgb;
    return BehindWave((behind * normalization + opaque * transmission) / visibility, visibility);
}

vec3 backgroundTap(ivec2 pixel, float waveDepth, vec2 waveSlope, vec3 original) {
    // Device depth is affine within a triangle. Another wave can own the tap's capture.
    float tapDepth = waveDepth + dot(waveSlope, vec2(pixel) + 0.5 - gl_FragCoord.xy);
    if (tapDepth <= 0.0 || tapDepth > 1.0) return original;
    if (inFront(texelFetch(OpaqueDepth, pixel, 0).r, tapDepth)) return original;

    float split = texelFetch(PortalWaveDepth, pixel, 0).r;
    if (split > 0.0 && abs(split - tapDepth) <= 0.000001) {
        BehindWave tap = backgroundAt(pixel, texelFetch(PortalForeground, pixel, 0));
        return tap.visibility > 0.0 ? tap.color : original;
    }

    // The bounds also resolve taps outside this wave's footprint when all layers are on one side.
    vec4 bounds = texelFetch(DepthBoundsSampler, pixel, 0);
    if (!inFront(bounds.b, tapDepth)) return texelFetch(CompositedColor, pixel, 0).rgb;
    if (bounds.g < deviceToLinearDepth(tapDepth)
            && sampleTransmittance(pixel, 100000.0, 1.0) >= OIT_FULLY_OPAQUE_TOTAL_TRANSMITTANCE)
        return texelFetch(OpaqueColor, pixel, 0).rgb;
    return original;
}

vec3 sampleBehind(vec2 uv, float waveDepth, vec2 waveSlope, vec3 original) {
    ivec2 extent = textureSize(OpaqueDepth, 0);
    vec2 position = uv * vec2(extent) - 0.5;
    ivec2 lower = ivec2(floor(position));
    vec2 fraction = fract(position);
    vec3 leftBottom = backgroundTap(clamp(lower, ivec2(0), extent - 1), waveDepth, waveSlope, original);
    vec3 rightBottom = backgroundTap(clamp(lower + ivec2(1, 0), ivec2(0), extent - 1), waveDepth, waveSlope, original);
    vec3 leftTop = backgroundTap(clamp(lower + ivec2(0, 1), ivec2(0), extent - 1), waveDepth, waveSlope, original);
    vec3 rightTop = backgroundTap(clamp(lower + ivec2(1, 1), ivec2(0), extent - 1), waveDepth, waveSlope, original);
    return srgbToLinear(mix(mix(leftBottom, rightBottom, fraction.x),
                            mix(leftTop, rightTop, fraction.x), fraction.y));
}
#else
vec3 sampleBehind(vec2 uv, float waveDepth, bool foreground, bool opaqueOnly, vec3 original) {
    ivec2 extent = textureSize(OpaqueDepth, 0);
    ivec2 lower = ivec2(floor(uv * vec2(extent) - 0.5));
    for (int y = 0; y < 2; y++) {
        for (int x = 0; x < 2; x++) {
            ivec2 pixel = clamp(lower + ivec2(x, y), ivec2(0), extent - 1);
            if (inFront(texelFetch(OpaqueDepth, pixel, 0).r, waveDepth)) return original;
            if (!opaqueOnly && inFront(texelFetch(DepthBoundsSampler, pixel, 0).b, waveDepth)) {
                if (!foreground) return original;
                opaqueOnly = true;
            }
        }
    }
    return srgbToLinear(opaqueOnly ? texture(OpaqueColor, uv).rgb : texture(CompositedColor, uv).rgb);
}
#endif

void main() {
    vec4 normal = texture(Sampler0, texCoord);
    float alpha = normal.a * vertexColor.a;
    float depth = portalParticleDepth(worldPosition);
#ifdef PORTALIX_LAYERED_REFRACTION
    vec2 waveSlope = vec2(dFdx(depth), dFdy(depth));
#endif
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    if (alpha <= 0.0 || inFront(texelFetch(OpaqueDepth, pixel, 0).r, depth)) discard;

    vec3 scene = texelFetch(CompositedColor, pixel, 0).rgb;
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(OpaqueDepth, 0));
    uv += (normal.xy * 2.0 - 1.0) * vec2(1, -1) * normal.a * 0.5 * vertexColor.a;
#ifdef PORTALIX_LAYERED_REFRACTION
    // The capture is relative to the nearest wave at this pixel.
    if (texelFetch(PortalWaveDepth, pixel, 0).r - depth > 0.000001) discard;
    BehindWave original = backgroundAt(pixel, texelFetch(PortalForeground, pixel, 0));
    if (original.visibility == 0.0) discard;
#else
    vec4 bounds = texelFetch(DepthBoundsSampler, pixel, 0);
    bool foreground = inFront(bounds.b, depth);
    // A mixed pixel has one RGB sum. Only its opaque contribution can be replaced independently.
    bool opaqueOnly = foreground && bounds.g > deviceToLinearDepth(depth);
    float visibility = 1.0;
    if (foreground) {
        visibility = sampleTransmittance(pixel, 100000.0, 1.0);
        if (visibility < OIT_FULLY_OPAQUE_TOTAL_TRANSMITTANCE) discard;
    }
    vec3 originalColor = foreground ? texelFetch(OpaqueColor, pixel, 0).rgb : scene;
    vec3 original = srgbToLinear(originalColor);
#endif
    vec3 refracted = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        vec2 tap = uv + TAP_OFFSETS[i] / 1024.0;
#ifdef PORTALIX_LAYERED_REFRACTION
        refracted += sampleBehind(tap, depth, waveSlope, original.color) * TAP_WEIGHTS[i];
#else
        refracted += sampleBehind(tap, depth, foreground, opaqueOnly, original) * TAP_WEIGHTS[i];
#endif
    }
    vec3 displaced = linearToSrgb(refracted * vertexColor.rgb);
#ifdef PORTALIX_LAYERED_REFRACTION
    fragColor = vec4(scene + (displaced - original.color) * original.visibility, alpha);
#else
    vec3 color = foreground ? scene + (displaced - originalColor) * visibility : displaced;
    fragColor = vec4(color, alpha);
#endif
}
