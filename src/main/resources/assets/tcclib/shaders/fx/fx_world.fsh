#version 150
// TCCLib fx-render own world fragment shader: straight-alpha texture shape tinted by final vertex RGBA.
// Blending decides alpha vs additive; the colour is never re-multiplied by the renderer.
uniform sampler2D uTex;
in vec2 vUv;
in vec4 vColor;
out vec4 fragColor;
void main() {
    vec4 texel = texture(uTex, vUv);
    fragColor = vec4(vColor.rgb * texel.rgb, vColor.a * texel.a);
}
