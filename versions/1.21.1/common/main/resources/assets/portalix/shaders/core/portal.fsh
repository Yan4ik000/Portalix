#version 330
#if defined(PORTALIX_TEMPORAL) && !defined(PORTALIX_LEGACY)
#moj_import <portalix:portal_transforms.glsl>
#else
#moj_import <minecraft:dynamictransforms.glsl>
#endif
#moj_import <minecraft:projection.glsl>
in vec2 portalUv;
in vec2 portalDepth;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D PortalScene;
#ifdef PORTALIX_LEGACY
uniform mat4 PortalReprojection;
#endif
in vec3 tangentPosition;
in vec3 bitangentPosition;
in vec3 screenPosition;
in vec4 noiseUv;
mat4 viewProjection;
#moj_import <portalix:color_space.glsl>
#ifdef PORTALIX_IRIS_HAND
uniform sampler2D PortalWorldDepth;
uniform sampler2D PortalHandDepth;
#endif

#define PORTALIX_SURFACE_FRAGMENT
#moj_import <portalix:portal_surface.glsl>

void main() {
    portalixSurfaceFragment();
}
