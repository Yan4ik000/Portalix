float portalAperture(vec2 uv, float opening) {
    float scale = clamp(opening, 0.0, 1.0);
    float radius = (-2.0 * scale + 3.0) * (scale * scale);
    vec2 offset = 2.0 * uv - 1.0;
    float distance = 1.0 / inversesqrt(max(abs(dot(offset, offset)), 1.0e-30));
    return radius * radius - distance >= 0.0 ? 1.0 : 0.0;
}

float portalWindowDepth(vec2 clipDepth) {
    float depth = clipDepth.x / clipDepth.y;
    return TextureMat[3].z > 0.5 ? depth : depth * 0.5 + 0.5;
}

float portalBiasDepth(float depth, bool reverseDepth) {
    // Resolve rounding at the coplanar wall without shifting the window by a pixel.
    const uint depthUlps = 8u;
    uint bits = floatBitsToUint(depth);
    return reverseDepth ? min(1.0, uintBitsToFloat(bits + depthUlps))
                        : uintBitsToFloat(max(depthUlps, bits) - depthUlps);
}

float portalSurfaceDepth(vec2 planeClip, bool scenePixel, bool reverseDepth) {
    float direction = reverseDepth ? 1.0 : -1.0;
    vec2 towardCamera = (ProjMat * ModelViewMat[3]).zw - planeClip;
    float offsetScale = 1.0 - ColorModulator.w;
    vec2 rimOffset = towardCamera * min(0.5, offsetScale);
    float projectedOffset = portalWindowDepth(planeClip + rimOffset);
    float offset = clamp(projectedOffset, 0.0, 1.0);
    float slope = max(abs(dFdx(offset)), abs(dFdy(offset)));
    float rimDepth = portalBiasDepth(clamp(offset + direction * slope, 0.0, 1.0), reverseDepth);

    // Allow one Sodium position step (1/32768 block), measured along the portal normal.
    // Clamping the rim first would shrink this margin as the camera crosses the plane.
    const float terrainStep = 1.0 / 128.0;
    float surfaceDepth = portalWindowDepth(planeClip + towardCamera * min(0.5, offsetScale * terrainStep));
#if defined(PORTALIX_IRIS_HAND) || defined(PORTALIX_IRIS_VIEW)
    float planeDepth = portalWindowDepth(planeClip);
    float biasedPlane = portalBiasDepth(clamp(planeDepth, 0.0, 1.0), reverseDepth);
    // At range, measure with the larger offset to retain subpixel precision.
    float positionError = offsetScale > 0.5 ? abs(surfaceDepth - planeDepth)
                                            : abs(projectedOffset - planeDepth) * terrainStep;
    float jitterError = 0.5 * fwidth(planeDepth);
    const float projectionError = 4.0 / 16777216.0;
    // Iris converts shader-pack depth to reverse Z. Its rounding survives even when
    // the entire physical offset of a distant portal is smaller than one depth step.
    float rimLimit = reverseDepth ? min(1.0, rimDepth + projectionError) : rimDepth;
    float surfaceOffset = min(abs(rimLimit - biasedPlane), positionError + projectionError + jitterError);
    return scenePixel ? biasedPlane + direction * surfaceOffset : rimLimit;
#else
    // The portal and terrain triangles round independently to the rasterizer's subpixel grid.
    surfaceDepth += direction * fwidth(surfaceDepth) / 256.0;
    return scenePixel ? portalBiasDepth(clamp(surfaceDepth, 0.0, 1.0), reverseDepth) : rimDepth;
#endif
}

vec4 portalRefraction(vec2 t0xy, vec3 t1xyz, vec3 t2xyz, vec3 t4xyz, float opening) {
    vec4 t0 = vec4(t0xy, 0, 0), t1 = vec4(t1xyz, 0), t2 = vec4(t2xyz, 0);
    vec4 t4 = vec4(t4xyz, 0);
    vec4 c0 = vec4(viewProjection[0][0], viewProjection[1][0], viewProjection[2][0], viewProjection[3][0]);
    vec4 c1 = -vec4(viewProjection[0][1], viewProjection[1][1], viewProjection[2][1], viewProjection[3][1]);
    vec4 c3 = vec4(viewProjection[0][3], viewProjection[1][3], viewProjection[2][3], viewProjection[3][3]);
    const vec4 c2 = vec4(0, 1, 0.5, 64);
    const vec4 c5 = vec4(-0.5, 1.5, 32, -0.00999999978);
    const vec4 c6 = vec4(-2, 3, 2, -1);
    const vec4 c7 = vec4(0.150000006, 0.850000024, 0, 0);
    vec4 r0 = vec4(0), r1 = vec4(0), r2 = vec4(0), r3 = vec4(0), r4 = vec4(0), r5 = vec4(0);
    vec4 r6 = vec4(0), r7 = vec4(0), r8 = vec4(0), r9 = vec4(0);
    r0.xyz = (t1).xyz;
    r0.w = (c2.yyyy).w;
    r1.w = (vec4(dot(r0, c3))).w;
    r7.w = ((vec4(1) / r1.wwww)).w;
    r8.w = ((vec4(1) / t4.zzzz)).w;
    r1.xy = ((c6.zzzz * t0 + c6.wwww)).xy;
    r2.w = (vec4(dot((r1).xy, (r1).xy) + (c2.xxxx).x)).w;
    r6.w = (inversesqrt(max(abs(r2.wwww), vec4(1.0e-30)))).w;
    r3.w = ((vec4(1) / r6.wwww)).w;
    r4.w = clamp(opening, 0.0, 1.0);
    r2.w = ((r4.wwww * c6.xxxx + c6.yyyy)).w;
    r4.w = ((r4.wwww * r4.wwww)).w;
    r2.w = ((r2.wwww * r4.wwww)).w;
    r5.w = ((r2.wwww * r2.wwww)).w;
    r2.y = (vec4(dot(r0, c1))).y;
    r9.w = (clamp(r3.wwww, 0.0, 1.0)).w;
    r2.y = (-r2.yyyy).y;
    r4.w = (pow(r9.wwww, c2.wwww)).w;
    r2.x = (vec4(dot(r0, c0))).x;
    r4.w = ((-r4.wwww + c2.yyyy)).w;
    r0.xy = ((r1.wwww + r2)).xy;
    r0.w = ((r2.wwww * -c5.yyyy + r3.wwww)).w;
    r0.xy = ((r0 * c2.zzzz)).xy;
    r1.w = ((r2.wwww * c5.xxxx)).w;
    r3.xy = ((r8.wwww * t4)).xy;
    r1.w = ((vec4(1) / r1.wwww)).w;
    r0.xy = ((r0 * r7.wwww + -r3)).xy;
    r1.w = (clamp((r0.wwww * r1.wwww), 0.0, 1.0)).w;
    r1.xy = ((r1 * r6.wwww)).xy;
    r0.w = ((r1.wwww * c6.xxxx + c6.yyyy)).w;
    r1.xy = ((r5.wwww * -r1)).xy;
    r1.w = ((r1.wwww * r1.wwww)).w;
    r1.xy = ((r4.wwww * r1)).xy;
    r0.w = ((r0.wwww * r1.wwww)).w;
    r1.xy = ((r1 * r0.wwww)).xy;
    r1.xy = ((r1 * c5.zzzz)).xy;
    r2.xy = ((r1.xxxx * r0 + r3)).xy;
    r0.xyz = (t2).xyz;
    r0.w = (c2.yyyy).w;
    r4.y = (vec4(dot(r0, c1))).y;
    r4.y = (-r4.yyyy).y;
    r4.x = (vec4(dot(r0, c0))).x;
    r0.w = (vec4(dot(r0, c3))).w;
    r0.xy = ((r4 + r0.wwww)).xy;
    r0.w = ((vec4(1) / r0.wwww)).w;
    r0.xy = ((r0 * c2.zzzz)).xy;
    r0.xy = ((r0 * r0.wwww + -r3)).xy;
    r0.xy = ((r1.yyyy * -r0 + r2)).xy;
    r0 = texture(Sampler0, (r0).xy);
    r0.rgb = srgbToLinear(r0.rgb);
    r1.w = (clamp((r2.wwww + r2.wwww), 0.0, 1.0)).w;
    r0.w = ((r2.wwww * r2.wwww + c5.wwww)).w;
    r2.w = ((r1.wwww + -r0.wwww)).w;
    r1.w = ((r3.wwww + -r0.wwww)).w;
    r0.w = ((-r3.wwww + c2.yyyy)).w;
    r2.w = ((vec4(1) / r2.wwww)).w;
    r1.w = (clamp((r1.wwww * r2.wwww), 0.0, 1.0)).w;
    r1.w = ((c6.zzzz * r1.wwww + c6.wwww)).w;
    r1.w = (abs(r1.wwww)).w;
    r1.w = ((r1.wwww * c7.xxxx + c7.yyyy)).w;
    r0.xyz = ((r0 * r1.wwww)).xyz;
    r0.w = (mix(c2.xxxx, c2.yyyy, greaterThanEqual(r0.wwww, vec4(0)))).w;
    return r0;
}

// The rim uses the same noise and coverage for the standard texture and cooperative tint.
vec2 portalRim(vec2 uv, vec4 t5, float opening, float idle, float inside) {
    // Inside the settled rim's inner radius (1 - 0.3), its opacity and color contribution are zero.
    vec2 center = 2.0 * uv - 1.0;
    if (opening >= 1.0 && idle >= 1.0 && dot(center, center) < 0.4899)
        return vec2(0.0);
    vec4 t0 = vec4(uv, 0, 0);
    vec4 r0 = vec4(0), r1 = vec4(0), r2 = vec4(0), r3 = vec4(0);
    vec4 r4 = vec4(0), r5 = vec4(0), r6 = vec4(0);
    const vec4 c0 = vec4(-2, 3, 2, -1);
    const vec4 c1 = vec4(0, 1, 13.333333, -0.300000012);
    const vec4 c2 = vec4(2.5, 0.0199999996, 0.5, -0.875);
    const vec4 c3 = vec4(0.875, 1.5, 0.800000012, 0.200000003);
    r0 = texture(Sampler1, (t5).xy);
    r1.w = clamp(opening, 0.0, 1.0);
    r0.w = ((r1.wwww * c0.xxxx + c0.yyyy)).w;
    r1.w = ((r1.wwww * r1.wwww)).w;
    r0.w = ((r0.wwww * r1.wwww)).w;
    r2.w = ((r0.wwww * r0.wwww + c1.wwww)).w;
    r1.w = ((r0.wwww * r0.wwww + -r2.wwww)).w;
    r3.w = ((vec4(1) / r1.wwww)).w;
    r1.xy = ((c0.zzzz * t0 + c0.wwww)).xy;
    r1.w = (vec4(dot((r1).xy, (r1).xy) + (c1.xxxx).x)).w;
    r1.w = (inversesqrt(max(abs(r1.wwww), vec4(1.0e-30)))).w;
    r1.w = ((vec4(1) / r1.wwww)).w;
    r2.w = ((-r2.wwww + r1.wwww)).w;
    r2.w = (clamp((r3.wwww * r2.wwww), 0.0, 1.0)).w;
    r3.w = ((r0.wwww * -r0.wwww + r1.wwww)).w;
    r0.w = (clamp((r0.wwww * c2.xxxx), 0.0, 1.0)).w;
    r3.w = (clamp((r3.wwww * c1.zzzz), 0.0, 1.0)).w;
    r4.w = ((-r3.wwww + c1.yyyy)).w;
    r3.w = inside;
    r1.w = (mix(r4.wwww, r2.wwww, r3.wwww)).w;
    r4.w = clamp(idle, 0.0, 1.0);
    r5.w = ((-r4.wwww + c1.yyyy)).w;
    r2.w = (max(r0.wwww, r5.wwww)).w;
    r0.w = ((r1.wwww * r2.wwww + c3.xxxx)).w;
    r6.w = ((r1.wwww * r2.wwww + c2.wwww)).w;
    r2.w = ((r1.wwww * r2.wwww)).w;
    r0.w = ((r0.wwww + -r6.wwww)).w;
    r5.w = ((vec4(1) / r0.wwww)).w;
    r0.xy = ((r0 * -c2.yyyy + t5.wzyx)).xy;
    r1 = texture(Sampler1, (r0).xy);
    r0.xy = ((r1 * -c2.yyyy + t5)).xy;
    r0 = texture(Sampler1, (r0).xy);
    r0.w = ((r1.yyyy + r0.yyyy)).w;
    r1.w = ((r0.wwww * c2.zzzz + -r6.wwww)).w;
    r0.w = ((r0.wwww * c2.zzzz)).w;
    r5.w = (clamp((r5.wwww * r1.wwww), 0.0, 1.0)).w;
    r1.w = ((r5.wwww * c0.xxxx + c0.yyyy)).w;
    r5.w = ((r5.wwww * r5.wwww)).w;
    r1.w = ((r1.wwww * -r5.wwww + c1.yyyy)).w;
    // A black noise texel must still leave a fully covered opening opaque.
    r0.w = 1.0 / max(r0.w, 1.0e-30);
    r4.w = clamp(r4.w * r0.w, 0.0, 1.0);
    r0.w = ((r4.wwww * c0.xxxx + c0.yyyy)).w;
    r4.w = ((r4.wwww * r4.wwww)).w;
    r0.w = ((r0.wwww * -r4.wwww + c1.yyyy)).w;
    r0.w = ((r3.wwww * r0.wwww)).w;
    r0.w = (clamp((r2.wwww * r1.wwww + r0.wwww), 0.0, 1.0)).w;
    r1.w = (inversesqrt(max(abs(r1.wwww), vec4(1.0e-30)))).w;
    r0.w = ((r0.wwww * c3.yyyy)).w;
    r1.w = ((vec4(1) / r1.wwww)).w;
    r3.w = (abs(t0.yyyy)).w;
    r2.w = (pow(r3.wwww, c3.yyyy)).w;
    r2.w = ((r2.wwww * c3.zzzz + c3.wwww)).w;
    r1.w = ((r1.wwww * r2.wwww)).w;
    return vec2(r0.w, r1.w);
}

#ifdef PORTALIX_SURFACE_FRAGMENT
uniform sampler2D PortalHistory;

#ifdef PORTALIX_TEMPORAL
uniform sampler2D PortalSceneDepth;
uniform sampler2D PortalHistoryDepth;

bool portalPreviousColumn(vec2 left, vec2 size, out vec2 previous, out float between) {
    if (left.x < 0.5 || left.x + 1.0 >= size.x || left.y < 0.5 || left.y > size.y - 0.5) return false;
    ivec2 pixel = ivec2(left);
    vec2 depth = vec2(texelFetch(PortalSceneDepth, pixel, 0).r,
                      texelFetch(PortalSceneDepth, pixel + ivec2(1, 0), 0).r);
    if (TextureMat[3].z < 0.5) depth = depth * 2.0 - 1.0;
    vec2 ndc = left * (2.0 / size) - 1.0;
    vec4 a = PortalReprojection * vec4(ndc, depth.x, 1.0);
    vec4 b = PortalReprojection * vec4(ndc + vec2(2.0 / size.x, 0.0), depth.y, 1.0);
    if (a.w <= 0.0 || b.w <= 0.0) return false;

    // Both rays must still span about one horizontal texel. At a silhouette
    // their parallax can differ enough to invert their order or leave a hole.
    vec2 start = (a.xy / a.w * 0.5 + 0.5) * size;
    vec2 end = (b.xy / b.w * 0.5 + 0.5) * size;
    if (any(greaterThan(abs(end - start - vec2(1.0, 0.0)), vec2(0.25)))) return false;
    float column = floor(0.5 * (start.x + end.x)) + 0.5;
    if (column < 0.5 || column >= size.x) return false;

    // Solve for the old column centre before perspective division. A sample
    // too close to either current ray adds little detail and amplifies error.
    float x = column * (2.0 / size.x) - 1.0;
    float da = a.x - x * a.w;
    float db = b.x - x * b.w;
    if (!(da < 0.0 && db > 0.0)) return false;
    between = da / (da - db);
    if (!(between >= 0.125 && between <= 0.875)) return false;
    vec4 clip = mix(a, b, between);
    float row = (clip.y / clip.w * 0.5 + 0.5) * size.y;
    if (row < 0.5 || row > size.y - 0.5) return false;

    // Check both rows used by linear filtering against the projected surface.
    // Window depth relative to the far plane scales with inverse distance.
    float expected = portalWindowDepth(clip.zw);
    float farDepth = ProjMat[3].z > 0.0 ? 0.0 : 1.0;
    float tolerance = max(8.0 / 16777216.0, abs(expected - farDepth) * 0.01);
    ivec2 lower = ivec2(column, row - 0.5);
    ivec2 upper = ivec2(column, ceil(row - 0.5));
    if (abs(texelFetch(PortalHistoryDepth, lower, 0).r - expected) > tolerance
        || abs(texelFetch(PortalHistoryDepth, upper, 0).r - expected) > tolerance) return false;
    previous = vec2(column, row) / size;
    return true;
}
#endif

vec3 portalSceneColor(vec2 uv) {
    float phase = TextureMat[0].w;
    if (phase == 0.0) return texture(PortalScene, uv).rgb;

    // The opposite quarter-texel shift places the old column halfway between two new ones.
    vec2 size = vec2(textureSize(PortalScene, 0));
    float width = size.x;
    float column = uv.x * width - 0.5;
    float left = floor(column) + 0.5;
    float t = fract(column);
    vec3 a = texture(PortalScene, vec2(left / width, uv.y)).rgb;
    vec3 b = texture(PortalScene, vec2((left + 1.0) / width, uv.y)).rgb;
    vec2 previous = vec2((left + 0.5 - phase * 0.5) / width, uv.y);
    float between = 0.5;
#ifdef PORTALIX_TEMPORAL
    if (phase > 1.5) {
        if (!portalPreviousColumn(vec2(left, uv.y * size.y), size, previous, between)) return mix(a, b, t);
    }
#endif
    vec3 mid = textureLod(PortalHistory, previous, 0.0).rgb;
    // Moving silhouettes, block updates and animated textures can invalidate a stationary ray.
    vec3 outside = abs(mid - clamp(mid, min(a, b), max(a, b)));
    if (any(greaterThan(outside, vec3(1.0 / 255.0)))) return mix(a, b, t);
    return t < between ? mix(a, mid, t / between) : mix(mid, b, (t - between) / (1.0 - between));
}

void portalixSurfaceFragment() {
    if (ModelOffset.x <= 0.0) discard;
    // Depth and rim coverage must agree even at the last pixel inside the opening.
    float inside = portalAperture(portalUv, ModelOffset.x);
    bool scenePixel = TextureMat[3].x > 0.5 && inside == 1.0;
    bool reverseDepth = ProjMat[3].z > 0.0;
    float surfaceDepth = portalSurfaceDepth(portalDepth, scenePixel, reverseDepth);
#ifdef PORTALIX_IRIS_HAND
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float hand = texelFetch(PortalHandDepth, pixel, 0).r;
    float world = texelFetch(PortalWorldDepth, pixel, 0).r;
    if (reverseDepth ? hand > world : hand < world) discard;
    if (TextureMat[3].x > 0.5 && (reverseDepth ? surfaceDepth < world : surfaceDepth > world)) discard;
#endif
    gl_FragDepth = surfaceDepth;
    viewProjection = ProjMat * ModelViewMat;
    vec2 fragmentUv = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0));
    vec2 rim = portalRim(portalUv, noiseUv, ModelOffset.x, 1.0 - ModelOffset.y, inside);
    float gradient = rim.x * rim.y;
    vec3 rimColor = TextureMat[3].y > 0.5
        ? gradient * ColorModulator.rgb
        : srgbToLinear(texture(Sampler2, vec2(gradient)).rgb) * 4.0;
    vec3 base;
    if (scenePixel) {
        base = srgbToLinear(portalSceneColor(fragmentUv * TextureMat[2].xy + TextureMat[2].zw));
    } else {
        vec4 refracted = vec4(0.0);
        if (ModelOffset.x < 1.0)
            refracted = portalRefraction(portalUv, tangentPosition, bitangentPosition, screenPosition, ModelOffset.x);
        if (refracted.a > 0.5) base = refracted.rgb;
        else {
            if (rim.x <= 1.0 / 255.0) discard;
            base = srgbToLinear(texture(Sampler0, fragmentUv).rgb);
        }
    }
    fragColor = vec4(linearToSrgb(clamp(mix(base, rimColor, clamp(rim.x, 0.0, 1.0)), 0.0, 1.0)), 1.0);
}
#endif
