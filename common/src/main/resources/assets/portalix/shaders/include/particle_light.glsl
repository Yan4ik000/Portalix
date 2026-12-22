float particlePeak(vec3 color) {
    return max(color.r, max(color.g, color.b));
}

// Shot sprites accumulate in linear light. Keep the texture's profile, but let
// the palette determine the hue even where the fiber texture is bluish.
vec4 shotParticle(vec4 texel, vec4 tint, float overbright, bool tinted, float u) {
    float intensity = min(1.0, particlePeak(srgbToLinear(texel.rgb)) * overbright);
    // The fiber fades along V. Locate its core across U so it stays
    // narrow and luminous all the way down the fading tail.
    float core = tinted ? smoothstep(0.62, 0.98, intensity * texel.a)
                        : 1.0 - smoothstep(0.0, 0.20, abs(u - 0.5));
    // Compress the range of palette intensities without normalizing dark
    // variants all the way to white or changing their channel ratios.
    float peak = particlePeak(tint.rgb);
    vec3 color = mix(tint.rgb, vec3(peak), 0.22 * core);
    float emission = intensity * (1.0 + 1.5 * core) * inversesqrt(max(peak, 0.04));
    // A dark neutral absorbs light. Keep it signed in the floating-point shot
    // buffer so overlapping fibers do not normalize it to the white palette.
    if (peak < 0.5 && all(equal(tint.rgb, vec3(peak)))) color = -color;
    return vec4(color * emission, texel.a * tint.a);
}

vec3 compositeShotLight(vec3 background, vec3 light) {
    float peak = particlePeak(light);
    float energy = abs(peak);
    if (energy == 0.0) return background;

    // Thin fibers need contrast against bright terrain as well as emission
    // in the dark. Use accumulated energy once, after all overlaps.
    float coverage = 1.0 - exp2(-5.5 * sqrt(energy));
    vec3 base = srgbToLinear(background);
    if (peak < 0.0) {
        // The charcoal rim peaks at 24/255 in linear light, even at full coverage.
        vec3 gray = vec3(24.0 / 255.0) * (0.44 + 0.56 * coverage);
        return linearToSrgb(mix(base, gray, coverage));
    }
    vec3 hue = max(light, vec3(0.0)) / energy;
    // On a surface of the same hue, separate the halo from the hot core
    // with a darker shoulder. This also keeps white trails visible on snow.
    float brightness = particlePeak(base);
    float match = brightness - particlePeak(abs(base - brightness * hue));
    float shoulder = 1.0 - smoothstep(0.10, 0.55, energy);
    vec3 body = hue * (0.44 + 0.56 * coverage) * (1.0 - match * shoulder);
    float core = smoothstep(0.06, 0.85, energy);
    vec3 glow = mix(body, vec3(1.0), 0.32 * core);
    return linearToSrgb(mix(base, glow, coverage));
}

vec4 gunParticle(vec4 texel, vec4 tint, float overbright) {
    vec3 light = srgbToLinear(texel.rgb) * overbright;
    // Let the weaker channels brighten at the center of the glass, while
    // keeping the outer glow and the fine filaments in the palette color.
    vec3 color = clamp(tint.rgb * light, 0.0, 1.0);
    float core = smoothstep(2.0, 14.0, particlePeak(light));
    color = mix(color, vec3(1.0), 0.04 * core);
    return vec4(linearToSrgb(color), min(1.0, texel.a * tint.a * (1.0 + 0.35 * core)));
}
