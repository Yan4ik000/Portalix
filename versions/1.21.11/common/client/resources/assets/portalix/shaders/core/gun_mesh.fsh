#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;
#ifdef PER_FACE_LIGHTING
in vec4 vertexPerFaceColorBack;
in vec4 vertexPerFaceColorFront;
#else
in vec4 vertexColor;
#endif
#ifndef NO_OVERLAY
in vec4 overlayColor;
#endif
#ifndef EMISSIVE
in vec4 lightMapColor;
#endif

out vec4 fragColor;

void main() {
    vec4 albedo = texture(Sampler0, texCoord0);
#ifdef ALPHA_CUTOUT
    if (albedo.a < ALPHA_CUTOUT) discard;
#endif
#ifdef PER_FACE_LIGHTING
    vec4 tint = gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack;
#else
    vec4 tint = vertexColor;
#endif
    vec4 shaded = albedo * tint * ColorModulator;
#ifndef NO_OVERLAY
    shaded.rgb = mix(overlayColor.rgb, shaded.rgb, overlayColor.a);
#endif
#ifndef EMISSIVE
    shaded *= lightMapColor;
#endif
    fragColor = apply_fog(shaded, sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
