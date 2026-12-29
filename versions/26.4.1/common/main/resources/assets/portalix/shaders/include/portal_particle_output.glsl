#include <portalix:portal_particle_depth.glsl>
#include <portalix:color_space.glsl>
#include <portalix:portal_particle_rim.glsl>

#include <minecraft:oit.glsl>

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void writePortalParticle(vec4 color) {
    float depth = portalEdgeDepth();
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(depth, color.a);
#elif defined(OIT_ACCUMULATE)
    fragColor = sampleColorForAccumulation(color, depth);
#else
    fragColor = color;
#endif
    gl_FragDepth = depth;
}
