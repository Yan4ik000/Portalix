#ifndef PORTALIX_OIT_SAMPLE
#define PORTALIX_OIT_SAMPLE

#include <minecraft:oit_common.glsl>

// OIT subpass inputs address gl_FragCoord only. Refraction also reads neighbouring
// pixels after composition, so these are the stored attachments sampled as textures.
uniform sampler2D DepthBoundsSampler;
uniform sampler2D Bins0;
#if OIT_TRANSMITTANCE_TARGET_COUNT > 1
uniform sampler2D Bins1;
#endif
#if OIT_TRANSMITTANCE_TARGET_COUNT > 2
uniform sampler2D Bins2;
#endif
#if OIT_TRANSMITTANCE_TARGET_COUNT > 3
uniform sampler2D Bins3;
#endif

vec4 portalBins(ivec2 pixel, int group) {
#if OIT_TRANSMITTANCE_TARGET_COUNT > 3
    if (group == 3) return texelFetch(Bins3, pixel, 0);
#endif
#if OIT_TRANSMITTANCE_TARGET_COUNT > 2
    if (group == 2) return texelFetch(Bins2, pixel, 0);
#endif
#if OIT_TRANSMITTANCE_TARGET_COUNT > 1
    if (group == 1) return texelFetch(Bins1, pixel, 0);
#endif
    return texelFetch(Bins0, pixel, 0);
}

float portalTotalTransmittance(ivec2 pixel) {
    return toTransmittance(portalBins(pixel, OIT_TRANSMITTANCE_TARGET_COUNT - 1).a);
}

float portalTransmittance(ivec2 pixel, float deviceDepth) {
    vec4 bounds = texelFetch(DepthBoundsSampler, pixel, 0);
    if (deviceDepth < bounds.a) return 0.0;
    float linearDepth = deviceToLinearDepth(deviceDepth);
    // At the last bin, interpolation excludes the farthest surface itself.
    // Shot light behind that surface passes through every layer.
    if (linearDepth > bounds.g) return portalTotalTransmittance(pixel);
    float span = max(0.0001, bounds.g + bounds.r);
    float depth = clamp(linearDepth + bounds.r, 0.0, span);

    // Vanilla reserves the last two intervals for the far end of large depth ranges.
    const float nearShare = 1.0 - 2.0 / float(OIT_NUMBER_OF_DEPTH_BINS);
    float nearLimit = min(10.0, nearShare * span);
    float normalized = depth <= nearLimit ? nearShare * depth / nearLimit
        : nearShare + (1.0 - nearShare) * (depth - nearLimit) / (span - nearLimit);
    float bin = normalized * float(OIT_NUMBER_OF_DEPTH_BINS - 1);
    int index = clamp(int(bin), 0, OIT_NUMBER_OF_DEPTH_BINS - 1);
    vec4 bins = portalBins(pixel, index / 4);
    int channel = index % 4;
    float before = channel != 0 ? bins[channel - 1]
        : index == 0 ? 0.0 : portalBins(pixel, index / 4 - 1).a;
    return toTransmittance(mix(before, bins[channel], fract(bin)));
}

#endif
