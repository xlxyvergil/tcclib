#version 150
// TCCLib fx-render own 2x2 box downsample for one bloom mip level.
uniform sampler2D uSrc;
uniform vec2 uTexel;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec2 h = uTexel * 0.5;
    vec3 s = texture(uSrc, vUv + vec2(-h.x, -h.y)).rgb
            + texture(uSrc, vUv + vec2( h.x, -h.y)).rgb
            + texture(uSrc, vUv + vec2(-h.x,  h.y)).rgb
            + texture(uSrc, vUv + vec2( h.x,  h.y)).rgb;
    fragColor = vec4(s * 0.25, 1.0);
}
