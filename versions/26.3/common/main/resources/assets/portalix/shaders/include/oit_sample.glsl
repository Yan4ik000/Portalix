#ifndef PORTALIX_OIT_SAMPLE
#define PORTALIX_OIT_SAMPLE

#include <minecraft:oit_common.glsl>
#include <minecraft:oit_depth_sample.glsl>
#include <minecraft:oit_sample.glsl>

float portalTotalTransmittance(ivec2 pixel) {
    return sampleTransmittance(pixel, 100000.0, 1.0);
}

#endif
