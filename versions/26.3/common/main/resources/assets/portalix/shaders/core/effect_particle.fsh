#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>
uniform sampler2D Sampler0;
layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif
#include <portalix:color_space.glsl>
#include <portalix:particle_light.glsl>
#include <minecraft:oit.glsl>

vec4 particleColor() {
    vec4 texel = texture(Sampler0, texCoord0);
#if PARTICLE_LINEAR_OUTPUT == 1
    return shotParticle(texel, vertexColor * ColorModulator, float(PARTICLE_OVERBRIGHT),
                        PARTICLE_TINTED == 1, texCoord0.x);
#elif PARTICLE_SPRITECARD == 1
    return gunParticle(texel, vertexColor * ColorModulator, float(PARTICLE_OVERBRIGHT));
#else
    vec4 color = texel * vertexColor * ColorModulator;
    color.rgb *= float(PARTICLE_OVERBRIGHT);
    return color;
#endif
}

void main() {
    vec4 color = particleColor();
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, min(0.99, color.a));
#elif defined(OIT_ACCUMULATE)
#if PARTICLE_LINEAR_OUTPUT == 1
    // Store linear light separately while using the same transmittance as world geometry.
    float transmittance = sampleTransmittance(ivec2(gl_FragCoord.xy), normalizeDepth(gl_FragCoord.z), 1.0);
    fragColor = vec4(color.rgb, color.a * transmittance);
#else
    color.a = min(0.99, color.a);
    fragColor = sampleColorForAccumulation(color);
#endif
#else
    fragColor = color;
#endif
}
