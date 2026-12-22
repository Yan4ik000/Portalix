#ifdef PORTALIX_TINTED_PARTICLE
uniform sampler2D Sampler1;
#endif

float portalEdgeDepth() {
    float depth = portalParticleDepth(worldPosition);
#ifdef PORTALIX_TINTED_PARTICLE
    // The surface offsets its outer lip by one pixel of depth slope and eight ULPs.
    // Keep coplanar ribbons in front of that lip on both sides of the aperture.
    float slope = max(abs(dFdx(gl_FragCoord.z)), abs(dFdy(gl_FragCoord.z)));
    bool reverseDepth = ProjMat[3].z > 0.0;
    float offset = clamp(gl_FragCoord.z + (reverseDepth ? slope : -slope), 0.0, 1.0);
    uint bits = floatBitsToUint(offset);
    return reverseDepth ? max(depth, min(1.0, uintBitsToFloat(bits + 16u)))
                        : min(depth, uintBitsToFloat(max(16u, bits) - 16u));
#else
    return depth;
#endif
}

vec4 portalParticle(vec4 texel, vec4 tint) {
    float alpha = texel.a * tint.a;
#ifdef PORTALIX_TINTED_PARTICLE
    // Additive edge textures carry their falloff in RGB.
    float profile = max(texel.r, max(texel.g, texel.b));
    vec3 local = worldPosition - ModelOffset;
    vec2 uv = vec2(2.0 * dot(local, TextureMat[0].xyz), -dot(local, TextureMat[1].xyz))
              * TextureMat[1].w;
    // Use the surface's vertical gradient, independent of the scrolling ribbon UV.
    float height = clamp(0.5 + 0.5 * uv.y, 0.0, 1.0);
    float gradient = 0.2 + 0.8 * pow(height, 1.5);
    gradient *= 1.0 + 0.5 * profile;
    vec3 color = TextureMat[2].w > 1.5
        ? srgbToLinear(texture(Sampler1, vec2(gradient)).rgb) * 4.0
        : tint.rgb * gradient;
    // Let the noisy surface show through on the inside of the aperture.
    float radius = length(uv) / max(TextureMat[3].w, 0.001);
    alpha *= profile * smoothstep(0.94, 1.04, radius);
#else
    vec3 color = srgbToLinear(texel.rgb) * tint.rgb;
#endif
    alpha = clamp(alpha, 0.0, 1.0);
    float coverage = 1.0 - (1.0 - alpha) * (1.0 - alpha) * (1.0 - 0.5 * alpha);
    return vec4(linearToSrgb(clamp(color, 0.0, 1.0)), coverage);
}
