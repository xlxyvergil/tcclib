#version 150
// TCCLib fx-render own emission-mask shader: accumulates the bloom-enabled layers' premultiplied
// emission (shape alpha once, layer colour once, per-layer binding tint) into the offscreen mask.
uniform sampler2D uTex;
uniform vec4 uTint;
in vec2 vUv;
in vec4 vColor;
out vec4 fragColor;
void main() {
    vec4 texel = texture(uTex, vUv);
    float a = texel.a * vColor.a;
    vec3 emission = texel.rgb * vColor.rgb * a * uTint.rgb;
    fragColor = vec4(emission * uTint.a, 1.0);
}
