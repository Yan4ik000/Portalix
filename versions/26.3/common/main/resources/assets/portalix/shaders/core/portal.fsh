#version 330
#extension GL_ARB_separate_shader_objects : require
#ifdef PORTALIX_TEMPORAL
#include <portalix:portal_transforms.glsl>
#else
#include <minecraft:dynamictransforms.glsl>
#endif
#include <minecraft:projection.glsl>
layout(location = 0) in vec2 portalUv;
layout(location = 5) in vec2 portalDepth;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D PortalScene;
layout(location = 1) in vec3 tangentPosition;
layout(location = 2) in vec3 bitangentPosition;
layout(location = 3) in vec3 screenPosition;
layout(location = 4) in vec4 noiseUv;
mat4 viewProjection;
#include <portalix:color_space.glsl>
#ifdef PORTALIX_IRIS_HAND
uniform sampler2D PortalWorldDepth;
uniform sampler2D PortalHandDepth;
#endif

#define PORTALIX_SURFACE_FRAGMENT
#include <portalix:portal_surface.glsl>

void main() {
    portalixSurfaceFragment();
}
