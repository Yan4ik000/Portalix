#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:light.glsl>

in vec3 Position;
in vec2 UV0;
in vec3 Normal;
uniform int FogShape;
#ifndef EMISSIVE
uniform sampler2D Sampler2;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
#endif

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    vec3 position = (TextureMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
    vertexDistance = fog_distance(position, FogShape);
    vertexColor = ColorModulator;
#ifndef EMISSIVE
    vec3 normal = normalize(transpose(inverse(mat3(TextureMat))) * Normal);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, vertexColor);
    vertexColor *= texelFetch(Sampler2, ivec2(ModelOffset.xy) / 16, 0);
#endif
    texCoord0 = UV0;
}
