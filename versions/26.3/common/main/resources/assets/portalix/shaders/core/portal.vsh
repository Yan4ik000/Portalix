#version 330
#extension GL_ARB_separate_shader_objects : require
#ifdef PORTALIX_TEMPORAL
#include <portalix:portal_transforms.glsl>
#else
#include <minecraft:dynamictransforms.glsl>
#endif
#include <minecraft:projection.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 0) out vec2 portalUv;
layout(location = 1) out vec3 tangentPosition;
layout(location = 2) out vec3 bitangentPosition;
layout(location = 3) out vec3 screenPosition;
layout(location = 4) out vec4 noiseUv;
layout(location = 5) out vec2 portalDepth;
#include <portalix:portal_vertex.glsl>

vec4 portalix_UnclippedPosition;

void main() {
    portalix_UnclippedPosition = writePortalVertex();
}
