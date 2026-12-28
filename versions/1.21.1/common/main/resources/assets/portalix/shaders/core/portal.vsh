#version 330
#if defined(PORTALIX_TEMPORAL) && !defined(PORTALIX_LEGACY)
#moj_import <portalix:portal_transforms.glsl>
#else
#moj_import <minecraft:dynamictransforms.glsl>
#endif
#moj_import <minecraft:projection.glsl>
in vec3 Position;
in vec2 UV0;
out vec2 portalUv;
out vec3 tangentPosition;
out vec3 bitangentPosition;
out vec3 screenPosition;
out vec4 noiseUv;
out vec2 portalDepth;
#moj_import <portalix:portal_vertex.glsl>

vec4 portalix_UnclippedPosition;

void main() {
    portalix_UnclippedPosition = writePortalVertex();
}
