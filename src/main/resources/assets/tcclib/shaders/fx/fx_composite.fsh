#version 150
// TCCLib fx-render own final additive composite of the accumulated bloom mip onto the main target.
uniform sampler2D uSrc;
uniform float uStrength;
uniform vec3 uTint;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec3 bloom = texture(uSrc, vUv).rgb;
    fragColor = vec4(bloom * uTint * uStrength, 0.0);
}
