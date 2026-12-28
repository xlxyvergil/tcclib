#version 150
// XLVLib fx-render own world vertex shader (GLSL 150 core, both MC lines).
in vec3 aPos;
in vec2 aUv;
in vec4 aColor;
uniform vec3 uVertexOrigin;
uniform mat4 uModelView;
uniform mat4 uProjection;
out vec2 vUv;
out vec4 vColor;
void main() {
    vUv = aUv;
    vColor = aColor;
    gl_Position = uProjection * (uModelView * vec4(aPos - uVertexOrigin, 1.0));
}
