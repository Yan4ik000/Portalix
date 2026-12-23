#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;

// Vulkan packs the inputs, so projected reserves the location before worldPosition.
layout(location = 2) in vec4 projected;
layout(location = 3) in vec3 worldPosition;
#include <portalix:portal_particle_output.glsl>
void main() {
    writePortalParticle(portalParticle(texture(Sampler0, texCoord), vertexColor));
}
