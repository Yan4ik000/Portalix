#version 330
#moj_import <minecraft:dynamictransforms.glsl>
uniform sampler2D Sampler0;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;
#moj_import <portalix:color_space.glsl>
#moj_import <portalix:particle_light.glsl>
void main() {
    vec4 texel = texture(Sampler0, texCoord0);
    if (PARTICLE_LINEAR_OUTPUT == 1) {
        fragColor = shotParticle(texel, vertexColor * ColorModulator, float(PARTICLE_OVERBRIGHT),
                             PARTICLE_TINTED == 1, texCoord0.x);
    } else if (PARTICLE_SPRITECARD == 1) {
        fragColor = gunParticle(texel, vertexColor * ColorModulator, float(PARTICLE_OVERBRIGHT));
    } else {
        vec4 color = texel * vertexColor * ColorModulator;
        color.rgb *= float(PARTICLE_OVERBRIGHT);
        fragColor = color;
    }
}
