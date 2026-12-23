#version 330
in vec2 portalUv;
in vec2 portalDepth;
uniform float HandClipZ;
uniform float Radius;

void main() {
    vec2 offset = portalUv * 2.0 - 1.0;
    if (dot(offset, offset) > Radius * Radius || portalDepth.x > HandClipZ * portalDepth.y) discard;
    gl_FragDepth = HandClipZ * 0.5 + 0.5;
}
