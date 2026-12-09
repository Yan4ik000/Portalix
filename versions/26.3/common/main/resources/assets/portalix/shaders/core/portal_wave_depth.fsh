#version 330
#extension GL_ARB_separate_shader_objects : require
#include <portalix:portal_particle_depth.glsl>

uniform sampler2D Sampler0;
uniform sampler2D OpaqueDepth;

layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;
layout(location = 3) in vec3 worldPosition;

void main() {
    float depth = portalParticleDepth(worldPosition);
    if (texture(Sampler0, texCoord).a * vertexColor.a <= 0.0
            || texelFetch(OpaqueDepth, ivec2(gl_FragCoord.xy), 0).r > depth) discard;
    gl_FragDepth = depth;
}
