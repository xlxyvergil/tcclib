#version 150
// TCCLib fx-render own separable Gaussian blur (linear-sampling 5-tap form of a 9-tap kernel).
uniform sampler2D uSrc;
uniform vec2 uDirection;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec3 s = texture(uSrc, vUv).rgb * 0.2270270270;
    vec2 o1 = uDirection * 1.3846153846;
    vec2 o2 = uDirection * 3.2307692308;
    s += texture(uSrc, vUv + o1).rgb * 0.3162162162;
    s += texture(uSrc, vUv - o1).rgb * 0.3162162162;
    s += texture(uSrc, vUv + o2).rgb * 0.0702702703;
    s += texture(uSrc, vUv - o2).rgb * 0.0702702703;
    fragColor = vec4(s, 1.0);
}
