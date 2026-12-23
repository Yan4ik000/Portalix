#version 330
uniform sampler2D Sampler0;
in vec2 texCoord;
in vec4 vertexColor;

// Vulkan packs the inputs, so projected reserves the location before worldPosition.
in vec4 projected;
in vec3 worldPosition;
out vec4 fragColor;
#moj_import <portalix:portal_particle_depth.glsl>
#moj_import <portalix:color_space.glsl>
#moj_import <portalix:portal_particle_rim.glsl>
void main() {
    gl_FragDepth = portalEdgeDepth();
    fragColor = portalParticle(texture(Sampler0, texCoord), vertexColor);
}
