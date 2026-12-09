vec4 writePortalVertex() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1);
    vec4 unclippedPosition = gl_Position;
    portalDepth = unclippedPosition.zw;

    gl_Position.z = gl_Position.w;

    tangentPosition = Position + TextureMat[0].xyz;
    bitangentPosition = Position + TextureMat[1].xyz;
    screenPosition = vec3(gl_Position.xy * 0.5 + gl_Position.ww * 0.5, gl_Position.w);
    portalUv = (UV0 - 0.5) * TextureMat[3].w + 0.5;
    vec2 scaledUv = ((UV0 - 0.5) / clamp(ModelOffset.x + 0.001, 0.001, 1.0) + 0.5) * 0.3;
    noiseUv = vec4(scaledUv + vec2(ModelOffset.z * 0.0275, 0), scaledUv + vec2(ModelOffset.z * -0.0275, 0));
    return unclippedPosition;
}
