#version 150
// TCCLib fx-render own fullscreen vertex shader (clip-space quad -> uv 0..1).
in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
